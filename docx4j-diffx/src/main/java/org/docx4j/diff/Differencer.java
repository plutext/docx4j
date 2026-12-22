/*
 *  Copyright 2007-2008, Plutext Pty Ltd.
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

package org.docx4j.diff;


import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.Marshaller;
import jakarta.xml.bind.Unmarshaller;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.XMLStreamWriter;
import javax.xml.transform.Source;
import javax.xml.transform.Templates;
import javax.xml.transform.TransformerConfigurationException;
import javax.xml.transform.stream.StreamSource;

import org.apache.commons.io.IOUtils;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.model.revisions.TrackedChanges;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Body;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.SdtContentBlock;
import org.eclipse.compare.StringComparator;
import org.eclipse.compare.rangedifferencer.RangeDifference;
import org.eclipse.compare.rangedifferencer.RangeDifferencer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.pageseeder.diffx.config.DiffConfig;
import org.xml.sax.InputSource;



/**
 * Capable of comparing a pair of:
 * - w:body (only lightly tested)
 * - w:sdtContent (used extensively)
 * - w:p (includes an algorithm aimed at producing a better diff)
 * 
 * See org.docx4j.samples.CompareDocuments for an example of how to use.
 * 
 * @author jason
 *
 */
public class Differencer {
	
	/*
	 * TODO:
	 * 
	 * - handle spaces properly (encode real spaces as something before splitting,
	 *   and add back in at end
	 *    
	 */

	protected static Logger log = LoggerFactory.getLogger(Differencer.class);

	/** What this Differencer's comparisons are set to do: docx4j.properties' settings, until set here */
	private CompareSettings settings = CompareSettings.fromProperties();

	/**
	 * Whether text deleted in one place and inserted in another is written as a move (w:moveFrom and w:moveTo, in
	 * named ranges), as Word's Compare writes it with its Moves setting on ({@code CompareMoves}), which is Word's
	 * default and docx4j's.  False gives a deletion and an insertion, as Word writes with Moves off and as docx4j
	 * wrote until 17.3.8.  The default is docx4j.properties' {@code docx4j.diff.compareMoves}, true where it is
	 * not given.  (CR-096 phase 6.)
	 *
	 * @since 17.3.8
	 */
	public void setCompareMoves(boolean compareMoves) {
		this.settings = settings.withMoves(compareMoves);
	}

	/** @since 17.3.8 */
	public boolean isCompareMoves() {
		return settings.moves;
	}

	/**
	 * Which Word's Compare the redline is written as: Word for Windows', the default, or Word for Mac's, which
	 * writes an insertion before the deletion it replaces and, of two equal things which swap, keeps the newer
	 * document's first ({@link CompareTarget}).  Either redline gives the older document when its changes are
	 * rejected and the newer when they are accepted.  The default is docx4j.properties'
	 * {@code docx4j.diff.target} ({@code windows} or {@code mac}), Word for Windows where it is not given; null
	 * here is Word for Windows.  (CR-096 phase 7.)
	 *
	 * @since 17.3.8
	 */
	public void setCompareTarget(CompareTarget target) {
		this.settings = settings.withTarget(target);
	}

	/** @since 17.3.8 */
	public CompareTarget getCompareTarget() {
		return settings.target;
	}


	// For XSLT
	public static void log(String message ) {		
		log.info(message);
	}
	
	

	static org.docx4j.wml.ObjectFactory wmlFactory = new org.docx4j.wml.ObjectFactory();
	
	// The rels used in the resulting diff, in the order it first names them, so that a caller adds them (and names their
	// parts) the same way on every run.  Until 17.3.8 a HashMap, whose order changed from run to run (Relationship has
	// no hashCode of its own).
	private Map<Relationship, Part> composedRels = new LinkedHashMap<Relationship,Part>();
	public Map<Relationship, Part> getComposedRels() {
		return composedRels;
	}
	
	
	
    final private static SimpleDateFormat RFC3339_FORMAT
    	= new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
    static {
    	// the pattern's 'Z' is a literal claiming UTC, so format in UTC
    	// (otherwise output depends on the JVM default timezone)
    	RFC3339_FORMAT.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
    }

		// SimpleDateFormat is not thread-safe see:
		//   http://bugs.sun.com/bugdatabase/view_bug.do?bug_id=6231579
		//   http://bugs.sun.com/bugdatabase/view_bug.do?bug_id=6178997
		// solution is to use stateless MessageFormat instead:
		// final private static String RFC3339_FORMAT = "yyyy-MM-dd'T'HH:mm:ss";
		// final private static String RFC3339_PATTERN = "{0,date," + RFC3339_FORMAT + "}";    	

    static Templates xsltDiffx2Wml;
    
	/**
	 * org/docx4j/diff/diffx2wml.xslt will be used by default
	 * to transform the diff output into a Word docx with tracked
	 * changes. This method allows you to use your own xslt 
	 * instead.
	 * @param xsltDiffx2Wml
	 */
	public static void setXsltDiffx2Wml(Templates xsltDiffx2Wml) {
		Differencer.xsltDiffx2Wml = xsltDiffx2Wml;
	}
    
    
    
    static Templates xsltMarkupInsert;
    static Templates xsltMarkupDelete;
    
    static {
		try {
			Source xsltSource = new StreamSource(org.docx4j.utils.ResourceUtils
					.getResource("org/docx4j/diff/diffx2wml.xslt"));
			xsltDiffx2Wml = XmlUtils.getTransformerTemplate(xsltSource);

			xsltSource = new StreamSource(org.docx4j.utils.ResourceUtils
					.getResource("org/docx4j/diff/MarkupInsert.xslt"));
			xsltMarkupInsert = XmlUtils.getTransformerTemplate(xsltSource);

			xsltSource = new StreamSource(org.docx4j.utils.ResourceUtils
					.getResource("org/docx4j/diff/MarkupDelete.xslt"));
			xsltMarkupDelete = XmlUtils.getTransformerTemplate(xsltSource);
		} catch (IOException e) {
			e.printStackTrace();
		} catch (TransformerConfigurationException e) {
			e.printStackTrace();
		}
    	
    }
    
//	/**
//	 * @param args
//	 */
//	public static void main(String[] args) throws Exception {
//		
//		String BASE_DIR = "/home/dev/workspace/docx4j/src/test/java/org/docx4j/diff/";
//		
//		// Test setup
//		String paraL = BASE_DIR + "t2R";		
//		String paraR = BASE_DIR + "t3L";
//		P pl = loadParagraph(paraL);
//		P pr = loadParagraph(paraR);
//		
//		// Result format
//		StreamResult result = new StreamResult(System.out);
//
//		// Run the diff - FIXME
//		Differencer pd = new Differencer();
//		pd.diff(pl, pr, result, null, null, null, null);
//		
//	}
	
	/**
	 * The id to be allocated to the ins/del
	 * @return
	 */
	public final static Integer getId() {		
		return ++nextId;		
	}
	public static Integer nextId = 0;

	
	/**
	 * Because the resulting document might be built out of the 
	 * results of a number of diffs, we need to be sure that the id's
	 * are unique across these diffs.
	 * 
	 * This is passed into the XSLT, where it is used as part
	 * of the generated rel id.
	 * 
	 * @return the 
	 */
	private String relsDiffIdentifier;  
	/**
	 * @param relsDiffIdentifier the relsDiffIdentifier to set
	 */
	public void setRelsDiffIdentifier(String relsDiffIdentifier) {
		this.relsDiffIdentifier = relsDiffIdentifier;
	}

	/**
	 * This is a Xalan extension function, invoked from diffx2wml.xslt
	 * 
	 * Any rel which is present in the results of the comparison must point to
	 * a valid target of the correct type, or the resulting document will
	 * be broken.  
	 * 
	 * So we pass the old and new rels objects, and
	 * progressively build up a List of relationships which will need to be
	 * in the resulting document.
	 * 
	 * Because the resulting document might be built out of the 
	 * results of a number of diffs, we need to be sure that the id's
	 * are unique across these diffs.
	 * 
	 * @return the 
	 */
	public static void registerRelationship(Differencer pd, 
			RelationshipsPart docPartRels, String relId,
			String newRelId ) {

		
		if (docPartRels==null) {
			// (In this case, Xalan won't even be able to find this function)
			return;
		}
		
		if (docPartRels.getRelationships()==null) {
			log.warn("relationships object is null!");
			return;
		}
		
		
		if (relId == null || relId.isEmpty()) {
			return; // nothing to compose: the element names no relationship (a hyperlink to a bookmark has w:anchor)
		}
		for (Relationship composed : pd.composedRels.keySet()) {
			if (newRelId.equals(composed.getId())) {
				// One relationship named twice (two hyperlinks to one target, one picture shown twice): composed once.
				// Until 17.3.8 each use composed another relationship of the same id, so the relationships part held
				// the id twice, or adding the second target part refused the whole compare.
				return;
			}
		}
		log.info("Looking for rel " + relId);
		Relationship r = docPartRels.getRelationshipByID(relId);
		if (r==null) {
			log.error("Couldn't find rel " + relId);
			return;
		}
//		log.info(".. targets " + r.getTarget());
		
		Part p = docPartRels.getPart(r);

		// The part goes into the other package (the caller adds it, renamed where its name is taken there): read its
		// content now, while its own package can find it.  Its content loads lazily, from its package's source, so
		// left unread it was looked for in the wrong package under its new name, and the save failed ("part
		// '/word/theme/theme12.xml' not found"); the samples loaded a BinaryPart first, but not an XML part.
		loadContent(p);
		
		Relationship r2 = (Relationship)XmlUtils.deepCopy(r, Context.jcRelationships);
		
		r2.setId(newRelId);
		log.debug(".. added rel " + newRelId + " -- " + r2.getTarget() );
		
		
		
		
		pd.composedRels.put(r2, p);

		if (p instanceof org.docx4j.openpackaging.parts.DrawingML.DiagramDataPart && newRelId.startsWith(relId)) {
			composeDiagramDrawing(pd, docPartRels, (org.docx4j.openpackaging.parts.DrawingML.DiagramDataPart) p, newRelId.substring(relId.length()));
		}
	}

	/**
	 * A diagram's drawing part (its cached shapes) goes with its data part.  The drawing is a relationship of the
	 * document part, as the diagram's other four parts are, but no attribute of dgm:relIds names it: the data part
	 * does, in its dsp:dataModelExt relId.  So that relationship is composed with the data part's, under a new id
	 * (the old one and the same suffix), and the data part's relId is set to it.  The data part is the compared
	 * document's own object, which the caller moves into the redline's package: its relId is changed in place.
	 */
	private static void composeDiagramDrawing(Differencer pd, RelationshipsPart docPartRels,
			org.docx4j.openpackaging.parts.DrawingML.DiagramDataPart data, String suffix) {
		try {
			org.docx4j.dml.diagram.CTDataModel model = data.getContents();
			if (model == null || model.getExtLst() == null) return;
			for (org.docx4j.dml.CTOfficeArtExtension e : model.getExtLst().getExt()) {
				Object v = XmlUtils.unwrap(e.getAny());
				String id = null;
				if (v instanceof org.docx4j.dml.diagram2008.CTDataModelExtBlock) {
					id = ((org.docx4j.dml.diagram2008.CTDataModelExtBlock) v).getRelId();
				} else if (v instanceof org.w3c.dom.Element && "dataModelExt".equals(((org.w3c.dom.Element) v).getLocalName())) {
					id = ((org.w3c.dom.Element) v).getAttribute("relId");
				}
				if (id == null || id.isEmpty() || docPartRels.getRelationshipByID(id) == null) continue;
				String newId = id + suffix;
				registerRelationship(pd, docPartRels, id, newId);
				if (v instanceof org.docx4j.dml.diagram2008.CTDataModelExtBlock) {
					((org.docx4j.dml.diagram2008.CTDataModelExtBlock) v).setRelId(newId);
				} else {
					((org.w3c.dom.Element) v).setAttribute("relId", newId);
				}
				return;
			}
		} catch (Exception e) {
			log.warn("Couldn't compose the drawing of diagram " + data.getPartName() + ": " + e.getMessage());
		}
	}

	/** A note composed for the redline: one of the older document's, under the id its deleted reference was given */
	private static final class ComposedNote {
		final boolean footnote;
		final org.docx4j.wml.CTFtnEdn note;
		/** the mc:Ignorable of the notes part it comes from: the prefixes its markup may use (w14:paraId ..) */
		final String ignorable;

		ComposedNote(boolean footnote, org.docx4j.wml.CTFtnEdn note, String ignorable) {
			this.footnote = footnote;
			this.note = note;
			this.ignorable = ignorable;
		}
	}

	/** The notes composed so far, and each one's id by its reference in the older document ("footnoteReference:3") */
	private final List<ComposedNote> composedNotes = new ArrayList<ComposedNote>();
	private final Map<String, String> composedNoteIds = new java.util.HashMap<String, String>();
	/** The next id a composed note takes, by kind: above every id of the newer document's notes of that kind */
	private final Map<String, java.math.BigInteger> nextNoteId = new java.util.HashMap<String, java.math.BigInteger>();
	/** The newer document's notes whose reference is inserted: {whether a footnote, its id, the author, the date} */
	private final List<Object[]> insertedNotes = new ArrayList<Object[]>();

	/**
	 * A Xalan extension function, invoked from diffx2wml.xslt for a deleted note reference (CR-096 section 3.13).
	 * <p>
	 * A deleted w:footnoteReference or w:endnoteReference names a note of the older document.  The redline goes
	 * into the newer document's package, whose notes part doesn't hold that note (or holds another under that id),
	 * and a reference to a note which isn't there is an error to Word.  So the older's note is copied, its content
	 * marked deleted as Word marks it, and given an id no note of the newer document has; the reference is given
	 * that id.  The copy is recorded here, as a composed relationship is, and {@link #addComposedParts} puts it
	 * into the redline's notes part.  Nothing is written to either document.
	 * <p>
	 * Relationships of the note's own (a hyperlink or a picture in it) are not carried.  Where the older
	 * document's relationships weren't given, nothing is composed and the reference is left out of the redline, as
	 * every note reference was until 17.3.8.
	 *
	 * @param relsOlder the older document part's relationships (a RelationshipsPart; anything else: none given)
	 * @param relsNewer the newer document part's relationships, whose notes the new id must not clash with
	 * @param kind footnoteReference or endnoteReference
	 * @param id the note's id in the older document
	 * @param author the revision's author, and its date (as the redline's other revisions have them)
	 * @return the note's id in the redline, or "" where it could not be composed
	 * @since 17.3.8
	 */
	public static String composeNote(Differencer pd, Object relsOlder, Object relsNewer, String kind, String id, String author, String date) {
		if (pd == null || !(relsOlder instanceof RelationshipsPart) || id == null || id.isEmpty()) return "";
		String key = kind + ":" + id;
		String done = pd.composedNoteIds.get(key);
		if (done != null) return done;
		boolean footnote = "footnoteReference".equals(kind);
		try {
			List<org.docx4j.wml.CTFtnEdn> from = notes(((RelationshipsPart) relsOlder).getSourceP(), footnote);
			if (from == null) return "";
			java.math.BigInteger wanted = new java.math.BigInteger(id.trim());
			org.docx4j.wml.CTFtnEdn note = null;
			for (org.docx4j.wml.CTFtnEdn n : from) {
				if (wanted.equals(n.getId())) note = n;
			}
			if (note == null) return "";
			java.math.BigInteger next = pd.nextNoteId.get(kind);
			if (next == null) {
				next = java.math.BigInteger.ONE;
				List<org.docx4j.wml.CTFtnEdn> taken = relsNewer instanceof RelationshipsPart ? notes(((RelationshipsPart) relsNewer).getSourceP(), footnote) : null;
				if (taken != null) {
					for (org.docx4j.wml.CTFtnEdn n : taken) {
						if (n.getId() != null && n.getId().compareTo(next) >= 0) next = n.getId().add(java.math.BigInteger.ONE);
					}
				}
			}
			pd.nextNoteId.put(kind, next.add(java.math.BigInteger.ONE));
			org.docx4j.wml.CTFtnEdn copy = XmlUtils.deepCopy(note);
			copy.setId(next);
			markRuns(copy.getContent(), true, author, date);
			org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart olderPart = (org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart) ((RelationshipsPart) relsOlder).getSourceP();
			pd.composedNotes.add(new ComposedNote(footnote, copy, footnote ? olderPart.getFootnotesPart().getContents().getIgnorable() : olderPart.getEndNotesPart().getContents().getIgnorable()));
			pd.composedNoteIds.put(key, next.toString());
			log.info("Composed the older document's " + kind + " " + id + " as note " + next);
			return next.toString();
		} catch (Exception e) {
			log.warn("Couldn't compose the older document's " + kind + " " + id + ": " + e.getMessage());
			return "";
		}
	}

	/**
	 * A Xalan extension function, invoked from diffx2wml.xslt for an inserted note reference: the note is the newer
	 * document's, and its content is to be marked inserted, as Word marks it.  It is recorded here, and
	 * {@link #addComposedParts} marks it in the redline's notes part.
	 *
	 * @return ""
	 * @since 17.3.8
	 */
	public static String insertedNote(Differencer pd, String kind, String id, String author, String date) {
		try {
			if (pd != null && id != null && !id.isEmpty()) {
				pd.insertedNotes.add(new Object[] { "footnoteReference".equals(kind), new java.math.BigInteger(id.trim()), author, date });
			}
		} catch (NumberFormatException e) {
			log.warn("An inserted " + kind + " with the id " + id);
		}
		return "";
	}

	/** A document part's footnotes, or endnotes; null where it has no such part (or is no document part) */
	private static List<org.docx4j.wml.CTFtnEdn> notes(Object documentPart, boolean footnote) throws org.docx4j.openpackaging.exceptions.Docx4JException {
		if (!(documentPart instanceof org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart)) return null;
		org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart mdp = (org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart) documentPart;
		if (footnote) return mdp.getFootnotesPart() == null ? null : mdp.getFootnotesPart().getContents().getFootnote();
		return mdp.getEndNotesPart() == null ? null : mdp.getEndNotesPart().getContents().getEndnote();
	}

	/**
	 * Every run of this content, in its paragraphs (and their hyperlinks and the like, and in tables), put in a
	 * w:del or a w:ins of its own; a deleted run's text becomes w:delText.  A run already in a revision is left.
	 */
	private static void markRuns(List<Object> content, boolean deleted, String author, String date) {
		for (int i = 0; i < content.size(); i++) {
			Object o = XmlUtils.unwrap(content.get(i));
			if (o instanceof org.docx4j.wml.R) {
				org.docx4j.wml.R run = (org.docx4j.wml.R) o;
				org.docx4j.wml.CTTrackChange revision;
				if (deleted) {
					deleteText(run.getContent());
					org.docx4j.wml.RunDel del = new org.docx4j.wml.RunDel();
					del.getCustomXmlOrSmartTagOrSdt().add(run);
					revision = del;
				} else {
					org.docx4j.wml.RunIns ins = new org.docx4j.wml.RunIns();
					ins.getCustomXmlOrSmartTagOrSdt().add(run);
					revision = ins;
				}
				revision.setId(java.math.BigInteger.valueOf(getId()));
				revision.setAuthor(author == null ? "" : author);
				if (date != null && !date.isEmpty()) {
					try {
						revision.setDate(javax.xml.datatype.DatatypeFactory.newInstance().newXMLGregorianCalendar(date));
					} catch (Exception e) {
						// (no date, then: it is optional)
					}
				}
				content.set(i, revision);
			} else if (o instanceof org.docx4j.wml.ContentAccessor && !(o instanceof org.docx4j.wml.RunDel) && !(o instanceof org.docx4j.wml.RunIns)) {
				markRuns(((org.docx4j.wml.ContentAccessor) o).getContent(), deleted, author, date);
			}
		}
	}

	/**
	 * A deleted run's text become w:delText: its w:t, and those in each branch of an mc:AlternateContent in it (an
	 * emoji's Fallback, which Word writes as w:delText in a deletion: round symex5, 2026-12-22).
	 */
	private static void deleteText(List<Object> runContent) {
		for (int k = 0; k < runContent.size(); k++) {
			Object c = runContent.get(k);
			if (XmlUtils.unwrap(c) instanceof org.docx4j.mce.AlternateContent) {
				org.docx4j.mce.AlternateContent ac = (org.docx4j.mce.AlternateContent) XmlUtils.unwrap(c);
				for (org.docx4j.mce.AlternateContent.Choice choice : ac.getChoice()) deleteText(choice.getAny());
				if (ac.getFallback() != null) deleteText(ac.getFallback().getAny());
			} else if (c instanceof jakarta.xml.bind.JAXBElement ? ((jakarta.xml.bind.JAXBElement<?>) c).getValue() instanceof org.docx4j.wml.Text
					&& "t".equals(((jakarta.xml.bind.JAXBElement<?>) c).getName().getLocalPart())
					: c instanceof org.docx4j.wml.Text) {
				// (a w:t in a branch is read as its @XmlRootElement class, not a JAXBElement)
				org.docx4j.wml.Text text = (org.docx4j.wml.Text) XmlUtils.unwrap(c);
				org.docx4j.wml.DelText delText = new org.docx4j.wml.DelText();
				delText.setValue(text.getValue());
				delText.setSpace(text.getSpace());
				runContent.set(k, delText);
			}
		}
	}

	/**
	 * Adds everything this comparison composed to the package the redline goes into: call it once, after the diff,
	 * with the redline's package (the newer document's, its body replaced by the redline).
	 * <ul>
	 * <li>The document part's image relationships are replaced by those composed: the redline names every picture,
	 * the newer document's too, by a composed id.</li>
	 * <li>Each composed relationship ({@link #getComposedRels()}) is added to the document part under its id: an
	 * external one as it is; a part (a picture, an embedded object, a chart, a diagram's parts, of either document)
	 * with the parts it names in turn, and theirs (a chart's workbook, its style and colours).  A part whose name
	 * the package already has is renamed, and its content type is registered.</li>
	 * <li>Each note composed for a deleted reference ({@link #composeNote}) is added to the document's footnotes or
	 * endnotes part, which is created, with the two separator notes Word writes, where the package has none.</li>
	 * <li>Each note whose reference is inserted has its content marked inserted.</li>
	 * </ul>
	 * Until 17.3.8 a caller did the first two itself (the CompareDocuments sample's handleRels), for the composed
	 * part alone: a chart came without its workbook.
	 * <p>
	 * A composed part is the compared document's own object: it is moved into the redline's package, not copied.
	 * A new footnotes or endnotes part is not named in the document's settings (w:footnotePr), which Word adds
	 * when it saves.
	 *
	 * @param redline the package the redline's body has been, or will be, put into
	 * @since 17.3.8
	 */
	public void addComposedParts(org.docx4j.openpackaging.packages.WordprocessingMLPackage redline) throws org.docx4j.openpackaging.exceptions.Docx4JException {
		org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart mdp = redline.getMainDocumentPart();
		RelationshipsPart rp = mdp.getRelationshipsPart();
		List<Relationship> images = new ArrayList<Relationship>();
		for (Relationship r : rp.getRelationships().getRelationship()) {
			if (org.docx4j.openpackaging.parts.relationships.Namespaces.IMAGE.equals(r.getType())) images.add(r);
		}
		for (Relationship r : images) rp.removeRelationship(r);
		for (Map.Entry<Relationship, Part> composed : composedRels.entrySet()) {
			Relationship r = composed.getKey();
			Part part = composed.getValue();
			if ("External".equals(r.getTargetMode())) {
				rp.getRelationships().getRelationship().add(r);
			} else if (part == null) {
				log.warn("No part for the composed relationship " + r.getId() + ": not added");
			} else {
				adopt(mdp, part, r.getId(), java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Part, Boolean>()));
			}
		}
		boolean hadFootnotes = mdp.getFootnotesPart() != null, hadEndnotes = mdp.getEndNotesPart() != null;
		for (ComposedNote composed : composedNotes) {
			notesOf(mdp, composed.footnote).add(composed.note);
			// The note may hold markup of the namespaces its own part declared ignorable (w14:paraId, w15, w16se ..):
			// the redline's notes part declares them so too, a part made here as one the package had.  Without it
			// such an attribute is not allowed where it stands.  (The part's marshalling declares each prefix named.)
			if (composed.footnote) {
				org.docx4j.wml.CTFootnotes notes = mdp.getFootnotesPart().getContents();
				notes.setIgnorable(ignorableWith(notes.getIgnorable(), composed.ignorable));
			} else {
				org.docx4j.wml.CTEndnotes notes = mdp.getEndNotesPart().getContents();
				notes.setIgnorable(ignorableWith(notes.getIgnorable(), composed.ignorable));
			}
		}
		if (!hadFootnotes && mdp.getFootnotesPart() != null) separatorIds(mdp, true);
		if (!hadEndnotes && mdp.getEndNotesPart() != null) separatorIds(mdp, false);
		for (Object[] inserted : insertedNotes) {
			List<org.docx4j.wml.CTFtnEdn> notes = notes(mdp, (Boolean) inserted[0]);
			if (notes == null) continue;
			for (org.docx4j.wml.CTFtnEdn note : notes) {
				if (inserted[1].equals(note.getId())) markRuns(note.getContent(), false, (String) inserted[2], (String) inserted[3]);
			}
		}
		insertedNotes.clear(); // (marked once, should this be called again)
		composedNotes.clear();
	}

	/**
	 * A part moved into the package of the part which is to name it, under this relationship id, and the parts it
	 * names with it: each is read from its own package first, added (renamed where the name is taken, its content
	 * type registered), and its own relationships then made again the same way.
	 */
	private static void adopt(org.docx4j.openpackaging.Base source, Part part, String relId, java.util.Set<Part> seen) throws org.docx4j.openpackaging.exceptions.Docx4JException {
		loadContent(part);
		// the parts it names, found while its own package can still find them
		List<Object[]> children = new ArrayList<Object[]>();
		RelationshipsPart own = part.getRelationshipsPart(false);
		if (own != null && own.getRelationships() != null && seen.add(part)) {
			for (Relationship r : new ArrayList<Relationship>(own.getRelationships().getRelationship())) {
				if ("External".equals(r.getTargetMode())) continue;
				Part child = own.getPart(r);
				if (child == null || child == part) continue;
				children.add(new Object[] { r, child });
			}
		}
		try {
			source.addTargetPart(part, org.docx4j.openpackaging.parts.relationships.RelationshipsPart.AddPartBehaviour.RENAME_IF_NAME_EXISTS, relId);
		} catch (org.docx4j.openpackaging.exceptions.InvalidFormatException e) {
			throw new org.docx4j.openpackaging.exceptions.Docx4JException("Couldn't add the composed part " + part.getPartName() + " to the redline's package", e);
		}
		org.docx4j.openpackaging.packages.OpcPackage into = source instanceof Part ? ((Part) source).getPackage() : source instanceof org.docx4j.openpackaging.packages.OpcPackage ? (org.docx4j.openpackaging.packages.OpcPackage) source : null;
		if (into != null && part.getPackage() != into) part.setPackage(into);
		for (Object[] child : children) {
			Relationship r = (Relationship) child[0];
			own.getRelationships().getRelationship().remove(r);
			adopt(part, (Part) child[1], r.getId(), seen);
		}
	}

	/** An mc:Ignorable value with another's prefixes added to it; null where neither names any */
	private static String ignorableWith(String ignorable, String more) {
		java.util.Set<String> prefixes = new java.util.LinkedHashSet<String>();
		for (String value : new String[] { ignorable, more }) {
			if (value == null) continue;
			for (String prefix : value.trim().split("\\s+")) {
				if (!prefix.isEmpty()) prefixes.add(prefix);
			}
		}
		if (prefixes.isEmpty()) return null;
		StringBuilder out = new StringBuilder();
		for (String prefix : prefixes) out.append(out.length() == 0 ? "" : " ").append(prefix);
		return out.toString();
	}

	/**
	 * A notes part made here ({@link #notesOf}): its two separator paragraphs given a w14:paraId of this code's own,
	 * the same each time, where the part's notes or the document use the ids.  There a save gives one to every
	 * paragraph lacking it, chosen at random (core's ParaIds), and the redline was not the same from one run to the
	 * next, the notes carried into the part keeping theirs (CR-096 phase 7).  Where nothing uses them, none is given,
	 * as a save gives none.
	 */
	private static void separatorIds(org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart mdp, boolean footnote)
			throws org.docx4j.openpackaging.exceptions.Docx4JException {
		List<org.docx4j.wml.CTFtnEdn> notes = notes(mdp, footnote);
		if (notes == null || !usesParaIds(notes) && !usesParaIds(mdp.getContent())) return;
		for (org.docx4j.wml.CTFtnEdn note : notes) {
			if (note.getType() == null) continue;
			// (any value below 0x80000000: 5E9A0001 and 5E9A0002 a footnotes part's, 5E9A0003 and 5E9A0004 an endnotes part's)
			int which = note.getType() == org.docx4j.wml.STFtnEdn.SEPARATOR ? 1
					: note.getType() == org.docx4j.wml.STFtnEdn.CONTINUATION_SEPARATOR ? 2 : 0;
			if (which == 0) continue;
			for (Object o : note.getContent()) {
				if (o instanceof P && (((P) o).getParaId() == null || ((P) o).getParaId().isEmpty())) {
					((P) o).setParaId(String.format("5E9A%04X", which + (footnote ? 0 : 2)));
				}
			}
		}
	}

	/** Whether any paragraph or row of this content has a w14:paraId (every branch of an mc:AlternateContent) */
	private static boolean usesParaIds(Object content) {
		final boolean[] found = new boolean[1];
		new org.docx4j.TraversalUtil(content, new org.docx4j.TraversalUtil.CallbackImpl() {
			@Override
			public List<Object> apply(Object o) {
				String id = o instanceof P ? ((P) o).getParaId() : o instanceof org.docx4j.wml.Tr ? ((org.docx4j.wml.Tr) o).getParaId() : null;
				if (id != null && !id.isEmpty()) found[0] = true;
				return null;
			}

			@Override
			public boolean shouldTraverse(Object o) {
				return !found[0];
			}
		}, org.docx4j.jaxb.McMode.ALL);
		return found[0];
	}

	/** The redline document's footnotes, or endnotes: its part's, or a new part's, holding the two separator notes */
	private static List<org.docx4j.wml.CTFtnEdn> notesOf(org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart mdp, boolean footnote) throws org.docx4j.openpackaging.exceptions.Docx4JException {
		List<org.docx4j.wml.CTFtnEdn> notes = notes(mdp, footnote);
		if (notes != null) return notes;
		String name = footnote ? "footnote" : "endnote";
		String xml = "<w:" + name + "s xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">";
		String[][] separators = { { "separator", "-1" }, { "continuationSeparator", "0" } };
		for (String[] separator : separators) {
			xml += "<w:" + name + " w:type=\"" + separator[0] + "\" w:id=\"" + separator[1] + "\"><w:p><w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>"
					+ "<w:r><w:" + separator[0] + "/></w:r></w:p></w:" + name + ">";
		}
		xml += "</w:" + name + "s>";
		try {
			if (footnote) {
				org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart part = new org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart();
				part.setJaxbElement((org.docx4j.wml.CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString(xml)));
				mdp.addTargetPart(part);
			} else {
				org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart part = new org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart();
				part.setJaxbElement((org.docx4j.wml.CTEndnotes) XmlUtils.unwrap(XmlUtils.unmarshalString(xml)));
				mdp.addTargetPart(part);
			}
		} catch (Exception e) {
			throw new org.docx4j.openpackaging.exceptions.Docx4JException("Couldn't make the redline's " + name + "s part", e);
		}
		return notes(mdp, footnote);
	}

	/** A part's content read from its own package's source, where it is loaded lazily (null: an external target). */
	private static void loadContent(Part p) {
		loadContent(p, java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Part, Boolean>()));
	}

	private static void loadContent(Part p, java.util.Set<Part> loaded) {
		try {
			if (p instanceof org.docx4j.openpackaging.parts.JaxbXmlPart) {
				((org.docx4j.openpackaging.parts.JaxbXmlPart<?>) p).getContents();
			} else if (p instanceof org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart) {
				((org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart) p).getBuffer();
			} else if (p instanceof org.docx4j.openpackaging.parts.XmlPart) {
				((org.docx4j.openpackaging.parts.XmlPart) p).getDocument();
			}
		} catch (Exception e) {
			log.warn("Couldn't read " + p.getPartName() + " before composing it: " + e.getMessage());
		}
		// ... and the parts it names in turn (a chart's workbook, its style and colours), which go with it
		RelationshipsPart own = p == null ? null : p.getRelationshipsPart(false);
		if (own == null || own.getRelationships() == null) return;
		for (Relationship r : own.getRelationships().getRelationship()) {
			if ("External".equals(r.getTargetMode())) continue;
			Part child = own.getPart(r);
			if (child != null && child != p && loaded.add(child)) loadContent(child, loaded);
		}
	}

	/**
	 * Compare 2 p objects, returning a result containing
	 * w:ins and w:del elements  
	 * 
	 * @param pl - the left paragraph
	 * @param pr - the right paragraph
	 * @param result 
	 */
	public void diff(P pl, P pr, javax.xml.transform.Result result, 
			String author, java.util.Calendar date,
			RelationshipsPart docPartRelsLeft, RelationshipsPart docPartRelsRight) {

		diff(pl, pr, result, 
				author, date, 
				docPartRelsLeft, docPartRelsRight,
				false);
	}

	public void diff(org.docx4j.wml.SdtContentBlock cbNewer, 
			org.docx4j.wml.SdtContentBlock cbOlder, 
			javax.xml.transform.Result result,
			String author, java.util.Calendar date,
			RelationshipsPart docPartRelsNewer, RelationshipsPart docPartRelsOlder) {
		
		this.diffWorker(asCompared(cbNewer), asCompared(cbOlder),
				result, author, date, docPartRelsNewer, docPartRelsOlder);
	}

	public void diff(org.docx4j.wml.Body newer, 
			org.docx4j.wml.Body older, 
			javax.xml.transform.Result result,
			String author, java.util.Calendar date,
			RelationshipsPart docPartRelsNewer, RelationshipsPart docPartRelsOlder) {
		
		this.diffWorker(asCompared(newer), asCompared(older),
				result, author, date, docPartRelsNewer, docPartRelsOlder);
	}
	
	/** The local names of WordprocessingML's tracked-change elements. */
	private static final java.util.Set<String> TRACKED_CHANGES = new java.util.HashSet<String>(java.util.Arrays.asList(
			"ins", "del", "moveFrom", "moveTo", "moveFromRangeStart", "moveToRangeStart", "rPrChange", "pPrChange",
			"sectPrChange", "tblPrChange", "tblPrExChange", "trPrChange", "tcPrChange", "tblGridChange", "numberingChange",
			"cellIns", "cellDel", "cellMerge"));

	/**
	 * The content marshalled as Word's compare reads it: with its own tracked changes accepted.  Word compares two
	 * documents as if their changes were accepted (and says so); diffx compared them as they stood, so its w:ins and
	 * w:del were written inside the input's own (an insertion in an insertion, a deletion in a deletion) and their
	 * ids could repeat the input's, which Word refuses.  Content with no tracked change is compared as it is; other
	 * content, as a copy with every change accepted ({@link TrackedChanges#acceptAllForConversion}).
	 *
	 * @param content a Body, an SdtContentBlock or a P
	 * @since 17.3.8
	 */
	static org.w3c.dom.Element asCompared(Object content) {
		org.w3c.dom.Element el = org.docx4j.XmlUtils.marshaltoW3CDomDocument(content).getDocumentElement();
		if (hasTrackedChanges(el)) {
			el = org.docx4j.XmlUtils.marshaltoW3CDomDocument(changesAccepted(content)).getDocumentElement();
		}
		withoutBookkeeping(el);
		mergeRuns(el);
		return el;
	}

	private static final String NS_W14 = "http://schemas.microsoft.com/office/word/2010/wordml";

	/**
	 * Removes from this marshalled copy what Word writes afresh at each save, and its compare ignores: every
	 * {@code w:rsid*} attribute (w:rsidR, w:rsidRPr, w:rsidRDefault, w:rsidP, w:rsidDel, w:rsidTr, w:rsidSect...),
	 * {@code w14:paraId} and {@code w14:textId}, and the elements {@code w:proofErr} and
	 * {@code w:lastRenderedPageBreak}.  Two documents Word saved separately carry different values in every
	 * paragraph, so no paragraph of one equalled any of the other: the top-level comparison matched nothing, the
	 * whole body was one changed range, and the redline was the newer document inserted and the older deleted.
	 * The redline is made from these copies, so it carries none of them either; Word writes them again when it
	 * saves, and docx4j gives the w14:paraId at save (ParaIds).  The caller's content is not changed.
	 *
	 * @since 17.3.8
	 */
	static void withoutBookkeeping(org.w3c.dom.Element root) {
		final String w = org.docx4j.openpackaging.parts.relationships.Namespaces.NS_WORD12;
		java.util.Deque<org.w3c.dom.Element> todo = new java.util.ArrayDeque<org.w3c.dom.Element>();
		todo.push(root);
		while (!todo.isEmpty()) {
			org.w3c.dom.Element e = todo.pop();
			org.w3c.dom.NamedNodeMap attrs = e.getAttributes();
			for (int i = attrs.getLength() - 1; i >= 0; i--) {
				org.w3c.dom.Node a = attrs.item(i);
				String ns = a.getNamespaceURI();
				String local = a.getLocalName();
				if (local == null) continue;
				if ((w.equals(ns) && local.startsWith("rsid"))
						|| (NS_W14.equals(ns) && ("paraId".equals(local) || "textId".equals(local)))) {
					e.removeAttributeNode((org.w3c.dom.Attr) a);
				}
			}
			for (org.w3c.dom.Node c = e.getFirstChild(); c != null; ) {
				org.w3c.dom.Node next = c.getNextSibling();
				if (c.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE) {
					if (w.equals(c.getNamespaceURI())
							&& ("proofErr".equals(c.getLocalName()) || "lastRenderedPageBreak".equals(c.getLocalName()))) {
						e.removeChild(c);
					} else {
						todo.push((org.w3c.dom.Element) c);
					}
				}
				c = next;
			}
		}
	}

	/**
	 * Merges, in this marshalled copy, adjacent runs of text which differ in nothing: two w:r next to each other,
	 * each holding only w:t (and its w:rPr), with equal attributes and equal w:rPr, become one, and its w:t one.
	 * Word starts a new run wherever an editing session touched the text, the two differing only in the w:rsid*
	 * which {@link #withoutBookkeeping} has removed; and the comparison can't match text across a run boundary only
	 * one document has: a sentence in one run against the same sentence in two had its second half deleted and
	 * inserted again, and a space at such a boundary likewise.  Word's compare shows no change there, and its
	 * redline has the text in one run (CR-096 section 3.1; phase 5).  A run holding anything else (a field's
	 * characters or code, a tab, a break, a drawing, an object, a symbol, a note reference ..) is left as it is,
	 * and so are the runs beside it, so that fields and objects keep their runs.  To be called after
	 * withoutBookkeeping.  The caller's content is not changed.
	 *
	 * @since 17.3.8
	 */
	static void mergeRuns(org.w3c.dom.Element root) {
		final String w = org.docx4j.openpackaging.parts.relationships.Namespaces.NS_WORD12;
		org.w3c.dom.NodeList all = root.getElementsByTagNameNS(w, "r");
		java.util.List<org.w3c.dom.Element> runs = new java.util.ArrayList<org.w3c.dom.Element>();
		for (int i = 0; i < all.getLength(); i++) runs.add((org.w3c.dom.Element) all.item(i));
		for (org.w3c.dom.Element r : runs) {
			if (r.getParentNode() == null || !textOnly(r)) continue; // merged into the run before it; or not text alone
			org.w3c.dom.Element rPr = child(r, "rPr");
			boolean merged = false;
			while (true) {
				org.w3c.dom.Node next = r.getNextSibling();
				if (!(next instanceof org.w3c.dom.Element) || !w.equals(next.getNamespaceURI()) || !"r".equals(next.getLocalName())) break;
				org.w3c.dom.Element nr = (org.w3c.dom.Element) next;
				if (!textOnly(nr) || !sameAttributes(r, nr)) break;
				org.w3c.dom.Element nrPr = child(nr, "rPr");
				if ((rPr == null) != (nrPr == null) || (rPr != null && !rPr.isEqualNode(nrPr))) break;
				if (nrPr != null) nr.removeChild(nrPr);
				while (nr.getFirstChild() != null) r.appendChild(nr.getFirstChild());
				nr.getParentNode().removeChild(nr);
				merged = true;
			}
			if (!merged) continue;
			org.w3c.dom.Element first = null;
			StringBuilder text = new StringBuilder();
			for (org.w3c.dom.Node c = r.getFirstChild(); c != null; ) {
				org.w3c.dom.Node following = c.getNextSibling();
				if (c instanceof org.w3c.dom.Element && "t".equals(c.getLocalName())) {
					text.append(c.getTextContent());
					if (first == null) first = (org.w3c.dom.Element) c;
					else r.removeChild(c);
				}
				c = following;
			}
			if (first != null) {
				first.setTextContent(text.toString());
				first.setAttributeNS("http://www.w3.org/XML/1998/namespace", "xml:space", "preserve");
			}
		}
	}

	/** Whether a run holds nothing but its properties and text (w:rPr, w:t), and some text element */
	private static boolean textOnly(org.w3c.dom.Element r) {
		final String w = org.docx4j.openpackaging.parts.relationships.Namespaces.NS_WORD12;
		boolean text = false;
		for (org.w3c.dom.Node c = r.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c.getNodeType() == org.w3c.dom.Node.TEXT_NODE && c.getNodeValue().trim().length() == 0) continue;
			if (!(c instanceof org.w3c.dom.Element) || !w.equals(c.getNamespaceURI())) return false;
			if ("t".equals(c.getLocalName())) text = true;
			else if (!"rPr".equals(c.getLocalName())) return false;
		}
		return text;
	}

	private static boolean sameAttributes(org.w3c.dom.Element a, org.w3c.dom.Element b) {
		org.w3c.dom.NamedNodeMap aa = a.getAttributes(), ba = b.getAttributes();
		int n = 0, m = 0;
		for (int i = 0; i < aa.getLength(); i++) {
			org.w3c.dom.Node at = aa.item(i);
			if ("http://www.w3.org/2000/xmlns/".equals(at.getNamespaceURI())) continue;
			n++;
			org.w3c.dom.Node other = at.getLocalName() == null ? ba.getNamedItem(at.getNodeName())
					: ba.getNamedItemNS(at.getNamespaceURI(), at.getLocalName());
			if (other == null || !at.getNodeValue().equals(other.getNodeValue())) return false;
		}
		for (int i = 0; i < ba.getLength(); i++) {
			if (!"http://www.w3.org/2000/xmlns/".equals(ba.item(i).getNamespaceURI())) m++;
		}
		return n == m;
	}

	private static org.w3c.dom.Element child(org.w3c.dom.Element r, String name) {
		for (org.w3c.dom.Node c = r.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c instanceof org.w3c.dom.Element && name.equals(c.getLocalName())) return (org.w3c.dom.Element) c;
		}
		return null;
	}

	/** A copy of the paragraph without Word's save bookkeeping ({@link #withoutBookkeeping}). */
	private static P withoutBookkeeping(P p) {
		try {
			org.w3c.dom.Element el = org.docx4j.XmlUtils.marshaltoW3CDomDocument(p).getDocumentElement();
			withoutBookkeeping(el);
			mergeRuns(el);
			return (P) XmlUtils.unwrap(XmlUtils.unmarshal(el));
		} catch (jakarta.xml.bind.JAXBException e) {
			throw new RuntimeException("Couldn't copy the paragraph to compare it", e);
		}
	}

	private static boolean hasTrackedChanges(org.w3c.dom.Element el) {
		org.w3c.dom.NodeList all = el.getElementsByTagNameNS(org.docx4j.openpackaging.parts.relationships.Namespaces.NS_WORD12, "*");
		for (int i = 0; i < all.getLength(); i++) {
			if (TRACKED_CHANGES.contains(all.item(i).getLocalName())) return true;
		}
		return false;
	}

	/** A copy of the content, its tracked changes accepted, in a scratch package's body (Body, SdtContentBlock or P). */
	static Object changesAccepted(Object content) {
		try {
			WordprocessingMLPackage scratch = WordprocessingMLPackage.createPackage();
			Body body = Context.getWmlObjectFactory().createBody();
			if (content instanceof Body) {
				body = (Body) XmlUtils.deepCopy(content);
			} else if (content instanceof SdtContentBlock) {
				for (Object o : ((SdtContentBlock) content).getContent()) body.getContent().add(XmlUtils.deepCopy(o));
			} else {
				body.getContent().add(XmlUtils.deepCopy(content));
			}
			scratch.getMainDocumentPart().getJaxbElement().setBody(body);
			int n = TrackedChanges.acceptAllForConversion(scratch);
			log.info("Compared with its " + n + " tracked change(s) accepted, as Word compares");
			Body accepted = scratch.getMainDocumentPart().getJaxbElement().getBody();
			if (content instanceof Body) return accepted;
			if (content instanceof SdtContentBlock) {
				SdtContentBlock cb = Context.getWmlObjectFactory().createSdtContentBlock();
				cb.getContent().addAll(accepted.getContent());
				return cb;
			}
			for (Object o : accepted.getContent()) {
				if (XmlUtils.unwrap(o) instanceof P) return XmlUtils.unwrap(o);
			}
			return Context.getWmlObjectFactory().createP(); // the paragraph accepted away
		} catch (org.docx4j.openpackaging.exceptions.InvalidFormatException e) {
			throw new RuntimeException("Couldn't accept the tracked changes before comparing", e);
		}
	}

	/**
	 * This is private, in order to control what objects the user
	 * can invoke diff on.  At present there are public methods for
	 * pairs of w:body, w:sdtContent, and w:p.  
	 * 
	 * TODO: consider/test w:table! 
	 */
	private void diffWorker(Node newer, 
			Node older, 
			javax.xml.transform.Result result,
			String author, java.util.Calendar date,
			RelationshipsPart docPartRelsNewer, RelationshipsPart docPartRelsOlder) {

		Writer diffxResult = new StringWriter();

		try {
			Docx4jDriver.diff(newer,
					   older,
					   diffxResult, settings);
			toWML( diffxResult.toString(),  result, author, date,
				docPartRelsNewer,  docPartRelsOlder);
		} catch (Exception exc) {
			throw new RuntimeException("diffWorker failed.", exc);
		} finally {
			IOUtils.closeQuietly(diffxResult);
		}
	}
	
	public  void toWML(String in, javax.xml.transform.Result result, String author, java.util.Calendar date,
			RelationshipsPart docPartRelsNewer, RelationshipsPart docPartRelsOlder) {
		
		if (log.isDebugEnabled()) {
			log.debug("in: " + in);
		}
		
		try {
			
			XMLInputFactory inputFactory = XMLInputFactory.newInstance();
			inputFactory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
			inputFactory.setProperty(XMLInputFactory.SUPPORT_DTD, false); // a DTD is merely ignored, its presence doesn't cause an exception
			
			/* 2014 09 09
			 * 
			 * For unknown reasons, diffx may write:
			 * 
			 *    <a14:useLocalDpi dfx:insert="true" val="0" ins:val="true"/>
			 *    
			 * ie without the namespace being declared.
			 * 
			 * Maybe something to do with the namespace being declared deep in the input?
			 * 
			 *    <a14:useLocalDpi xmlns:a14="http://schemas.microsoft.com/office/drawing/2010/main" val="0"/>
			 *    
			 * This is a crude workaround.   
			 */
			int nsIndex = in.indexOf("xmlns:");
			int closeTag = in.indexOf(">", nsIndex);
			String topLevelDecs = in.substring(0, closeTag);
			
			log.debug(topLevelDecs);
			if (topLevelDecs.contains("xmlns:a14")) {
				// OK
			} else {
				in = topLevelDecs + " xmlns:a14=\"http://schemas.microsoft.com/office/drawing/2010/main\""
						+ in.substring(closeTag);
			}
			// 2017 10 02: workaround for where right side contains w14:paraId, but left side doesn't
			if (topLevelDecs.contains("xmlns:w14")) {
				// OK
			} else {
				in = topLevelDecs + " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\""
						+ in.substring(closeTag);
			}
			if (topLevelDecs.contains("xmlns:o")) {
				// OK
			} else {
				in = topLevelDecs + " xmlns:o=\"urn:schemas-microsoft-com:office:office\""
						+ in.substring(closeTag);
			}
			
			
			if (log.isDebugEnabled() ) {
				log.debug("Diff result:" + in);
			} 
			Reader reader = new StringReader(in);
			
			String simplified = null;
				try {
					simplified = combineAdjacent(inputFactory.createXMLStreamReader(reader) );
				} catch (XMLStreamException e) {
					// diffx's output isn't well-formed: there is no redline to write.  Until 17.3.8 this was printed and
					// the compare went on with nothing, a NullPointerException printed too, and the result left empty
					throw new RuntimeException("The difference diffx computed isn't well-formed XML, so no redline can be "
							+ "written from it: " + e.getMessage(), e);
//					log.debug("left: " + XmlUtils.marshaltoString(objectLeft, true, false));
//					log.debug("right: " + XmlUtils.marshaltoString(objectRight, true, false));					
				}
			
			log.debug("\n\n Diff'd input to transform: \n\n" + simplified );
							
			StreamSource src = new StreamSource(new StringReader(simplified));
			transformDiffxOutputToWml(result, author, date, docPartRelsNewer,
					docPartRelsOlder, src, mayHoldMoves(simplified));
			
		} catch (RuntimeException exc) {
			throw exc;
		} catch (Exception exc) {
			throw new RuntimeException("Couldn't write the redline: " + exc.getMessage(), exc); // printed before 17.3.8
		}			
		
	}

	/**
	 * @param result
	 * @param author
	 * @param date
	 * @param docPartRelsLeft
	 * @param docPartRelsRight
	 * @param src
	 * @throws Exception
	 */
	private void transformDiffxOutputToWml(javax.xml.transform.Result result,
			String author, java.util.Calendar date,
			RelationshipsPart docPartRelsLeft,
			RelationshipsPart docPartRelsRight, StreamSource src, boolean mayHoldMoves)
			throws Exception {
		Map<String, Object> transformParameters = new java.util.HashMap<String, Object>();
					
		String dateString;
		if (date!=null) {				
			dateString = RFC3339_FORMAT.format(date.getTime()) ;
		} else {
			// TODO FIXME - JAXB requires a real date.
			// What to give it?  
			// The alternative is to change the xslt
			// to omit the @date entirely if its unknown
			dateString = "2009-03-11T17:57:00Z";
		}
		transformParameters.put("Differencer", this);
		transformParameters.put("date", dateString);
		transformParameters.put("author", author);
		transformParameters.put("docPartRelsLeft",  docPartRelsLeft);
		transformParameters.put("docPartRelsRight", docPartRelsRight);
		transformParameters.put("relsDiffIdentifier", relsDiffIdentifier);  
		
		// Word for Mac writes an equation's newer structure first (CR-096 phase 7, section 3.18).  Given always: the
		// transformer may be one used before.
		transformParameters.put("insertionFirst", settings.order() == EditScript.ChangeOrder.INSERTION_FIRST ? "true" : "false");

		log.debug("invoking xsltDiffx2Wml");
		if (!settings.moves || !mayHoldMoves) {
			XmlUtils.transform(src, xsltDiffx2Wml, transformParameters, result);
			return;
		}
		// Moves (CR-096 phase 6): the redline is written to a DOM, MoveMarkup rewrites what was moved, and the DOM is
		// then written to the caller's result as the stylesheet would have written it
		javax.xml.transform.dom.DOMResult redline = new javax.xml.transform.dom.DOMResult();
		XmlUtils.transform(src, xsltDiffx2Wml, transformParameters, redline);
		Node node = redline.getNode();
		if (node instanceof Document) MoveMarkup.apply((Document) node, settings.mirrored());
		javax.xml.transform.Transformer copy = XmlUtils.getTransformerFactory().newTransformer();
		copy.setOutputProperties(xsltDiffx2Wml.getOutputProperties());
		copy.transform(new javax.xml.transform.dom.DOMSource(node), result);
	}

	/**
	 * Whether a difference as diffx wrote it holds both something deleted and something inserted: only then can the
	 * redline hold a move, and only then is it built as a DOM for {@link MoveMarkup}.
	 */
	static boolean mayHoldMoves(String diffx) {
		return (diffx.contains("dfx:delete") || diffx.contains("del>") || diffx.contains("dfx:mark=\"del\""))
				&& (diffx.contains("dfx:insert") || diffx.contains("ins>") || diffx.contains("dfx:mark=\"ins\""));
	}
	
	public void markupAsInsertion(org.docx4j.wml.SdtContentBlock cbLeft, 
			javax.xml.transform.Result result,
			String author, java.util.Calendar date,
			RelationshipsPart docPartRelsLeft) {

		Writer diffxResult = new StringWriter();
				
		try {

	    	// Now marshall it
			JAXBContext jc = Context.jc;
			Marshaller marshaller=jc.createMarshaller();
			org.w3c.dom.Document doc = org.docx4j.XmlUtils.neww3cDomDocument();

			marshaller.marshal(cbLeft, doc);
			
			
			Map<String, Object> transformParameters = new java.util.HashMap<String, Object>();
						
			if (date!=null) {				
				String dateString = RFC3339_FORMAT.format(date.getTime()) ;
				transformParameters.put("date", dateString);
			}
			
			transformParameters.put("Differencer", this);
			transformParameters.put("author", author);
			transformParameters.put("docPartRelsLeft",  docPartRelsLeft);
			transformParameters.put("docPartRelsRight", null);
			transformParameters.put("relsDiffIdentifier", relsDiffIdentifier);  
			XmlUtils.transform(doc, xsltMarkupInsert, transformParameters, result);
			
		} catch (Exception exc) {
			throw new RuntimeException("Couldn't mark the content inserted: " + exc.getMessage(), exc); // printed before 17.3.8
		}					

	}

	public void markupAsDeletion(org.docx4j.wml.SdtContentBlock cbLeft, 
			javax.xml.transform.Result result,
			String author, java.util.Calendar date,
			RelationshipsPart docPartRelsRight) {

		Writer diffxResult = new StringWriter();
				
		try {

	    	// Now marshall it
			JAXBContext jc = Context.jc;
			Marshaller marshaller=jc.createMarshaller();
			org.w3c.dom.Document doc = org.docx4j.XmlUtils.neww3cDomDocument();

			marshaller.marshal(cbLeft, doc);
			
			
			Map<String, Object> transformParameters = new java.util.HashMap<String, Object>();
						
			if (date!=null) {				
				String dateString = RFC3339_FORMAT.format(date.getTime()) ;
				transformParameters.put("date", dateString);
			}
			
			transformParameters.put("Differencer", this);
			transformParameters.put("author", author);
			transformParameters.put("docPartRelsLeft",  null);
			transformParameters.put("docPartRelsRight", docPartRelsRight);
			transformParameters.put("relsDiffIdentifier", relsDiffIdentifier);  
			log.debug("applying xsltMarkupDelete");
			XmlUtils.transform(doc, xsltMarkupDelete, transformParameters, result);
			
		} catch (Exception exc) {
			throw new RuntimeException("Couldn't mark the content deleted: " + exc.getMessage(), exc); // printed before 17.3.8
		}					

	}
	
	
	/**
	 * Compare 2 p objects, returning a result containing
	 * w:ins and w:del elements  
	 * 
	 * @param pl - the left paragraph
	 * @param pr - the right paragraph
	 * @param result 
	 */
	public void diff(P pl, P pr, javax.xml.transform.Result result,
			String author, java.util.Calendar date,
			RelationshipsPart docPartRelsLeft, RelationshipsPart docPartRelsRight,
			boolean preProcess) {
		
		
		
		/* In order to get an optimal result when comparing 2 WML paragraphs,
		 * it helps if each can be made to contain matching runs.
		 * 
		 * TODO: ensure each w:r contains one and only one w:t 
		 * 
		 * The process for achieving this involves running the LCS algorithm
		 * on the string content of the paragraph.
		 * 
		 * At this point, you'd actually be done, if you didn't care about
		 * run formatting.  
		 * 
		 * But we do care about run formatting, so the relevant formatting 
		 * is then re-attached to each of the sets of runs.
		 * 
		 * The XML diff is then run on these 'normalised' paragraphs. 
		 * It will tell which of the w:t have been populated/deleted, and
		 * what formatting has changed on their w:r elements.   
		 * 
		 * In terms of actual performance (versus plain old diffx), the
		 * main case where the pre-processing helps:
		 * 
		 * 1. t2R cf t3L
		 * 
			  Left input 
					
					<w:p>
					    <w:r>
					        <w:t xml:space="preserve">The quick brown </w:t>
					    </w:r>
					    <w:r>
					        <w:rPr>
					            <w:b/>
					            <w:sz w:val="28"/>
					            <w:szCs w:val="28"/>
					        </w:rPr>
					        <w:t>fox</w:t>
					    </w:r>
					    <w:r>
					        <w:t xml:space="preserve"> jumped over the </w:t>
					    </w:r>
					    <w:r>
					        <w:rPr>
					            <w:u w:val="single"/>
					        </w:rPr>
					        <w:t>lazy</w:t>
					    </w:r>
					    <w:r>
					        <w:t xml:space="preserve"> dog.</w:t>
					    </w:r>
					</w:p> 
					
					
			  Right input 
					
					<w:p>
					    <w:r>
					        <w:t>The quick brown fox jumped high </w:t>
					    </w:r>
					    <w:r>
					        <w:t>high over the lazy dog.</w:t>
					    </w:r>
					</w:p>		 
					
					    
		 * 
		 */

        // compared as Word compares: each paragraph with its own tracked changes accepted (see asCompared)
        if (hasTrackedChanges(org.docx4j.XmlUtils.marshaltoW3CDomDocument(pl).getDocumentElement())) pl = (P) changesAccepted(pl);
        if (hasTrackedChanges(org.docx4j.XmlUtils.marshaltoW3CDomDocument(pr).getDocumentElement())) pr = (P) changesAccepted(pr);
        pl = withoutBookkeeping(pl); // Word's save bookkeeping is not compared (17.3.8)
        pr = withoutBookkeeping(pr);

        String leftXmlOld = null;
        String rightXmlOld = null;
        if (!preProcess || log.isDebugEnabled() ) {
	        leftXmlOld = org.docx4j.XmlUtils.marshaltoString(pl, true, false);
	        rightXmlOld = org.docx4j.XmlUtils.marshaltoString(pr, true, false);
	        	// NB boolean prettyprint must be set to false
	        	// with diffxConfig 
				//    .setIgnoreWhiteSpace(false);
				//    .setPreserveWhiteSpace(true);
	        	// because otherwise we get ins, del around
	        	// indentation whitespace, and this 
	        	// breaks the transform to wml.

        }

		if (!preProcess) {
			
	        String naive = getDiffxOutput(leftXmlOld, rightXmlOld);

	        // Debug purposes only!
	        log.debug("\n\n naive difference \n\n" );	        
	        log.debug(naive) ;
	        
	        
	        log.info("\n\n <p> difference without preprocessing </p> \n\n" );
			try {
				
				XMLInputFactory inputFactory = XMLInputFactory.newInstance();
				inputFactory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
				inputFactory.setProperty(XMLInputFactory.SUPPORT_DTD, false); // a DTD is merely ignored, its presence doesn't cause an exception
				
				//java.io.InputStream is = new java.io.ByteArrayInputStream(naive.getBytes("UTF-8"));
				Reader reader = new StringReader(naive);
				String simplified = combineAdjacent(inputFactory.createXMLStreamReader(reader) );
				
				log.debug("\n\n combineAdjacent: \n\n" + simplified );
								
				StreamSource src = new StreamSource(new StringReader(simplified));
				Map<String, Object> transformParameters = new java.util.HashMap<String, Object>();
				// TODO: the date argument is never passed to the transform here
				// (unlike the Body path via transformDiffxOutputToWml), so this
				// path emits w:date="" on w:ins/w:del
				transformParameters.put("Differencer", this);
				transformParameters.put("author", author);
				transformParameters.put("docPartRelsLeft",  docPartRelsLeft);
				transformParameters.put("docPartRelsRight", docPartRelsRight);
				transformParameters.put("relsDiffIdentifier", relsDiffIdentifier);  
				XmlUtils.transform(src, xsltDiffx2Wml, transformParameters, result);
				
			} catch (Exception exc) {
				throw new RuntimeException("Couldn't compare the paragraphs: " + exc.getMessage(), exc); // printed before 17.3.8
			}			
			
			return;
		}
        
        
		// Compute LCS
		StringComparator left = new StringComparator(pl.toString());
		StringComparator right = new StringComparator(pr.toString());
		org.eclipse.compare.internal.LCSSettings settings = new org.eclipse.compare.internal.LCSSettings();
		
		RangeDifference[] rd = RangeDifferencer.findRanges(settings, left, right); 
		
		// Debug Output
		if (log.isDebugEnabled()) {
			log.debug("\n\n RangeDifferences \n\n");									
	        for (int x=0; x<rd.length; x++) {    
	        	log.debug (
	        			toRangeString( left, rd[x].leftStart(), rd[x].leftLength(), true )
	        			+ rd[x].kindString() 
	        			+ toRangeString( right, rd[x].rightStart(), rd[x].rightLength(), true ) );
	        }
		}
        
        // Now build appropriate replacement paragraph content
        List<Object> pLeftReplacement = new ArrayList<Object>();
        List<Object> pRightReplacement = new ArrayList<Object>();
        
        // Which of the _existing_ w:r we are up to
        int pLeftIndex = 0; 
        int pRightIndex = 0;    	
		
		int[] leftCounts = getParagraphRunTextWordCounts(pl); 
		
//    	StringBuilder debug = new StringBuilder();
//    	debug.append("{ ");
//		for (int i=0; i < leftCounts.length; i++) {
//	    	try {
//				debug.append( leftCounts[i] + ", ");
//			} catch (RuntimeException e) {
//			}
//		}
//    	System.out.println(debug);
		
		int[] rightCounts = getParagraphRunTextWordCounts(pr); 
		
		int leftWordCounter = -1;
		int rightWordCounter = -1;
        
        for (int x=0; x<rd.length; x++) {
        
        	// The original runs are always longer than 
        	// each rd

    		// We will definitely require a new run 
    		// structure for each side
    		R currentLeftStructure = createRunStructure("",
    				pl, pLeftIndex );
        	R currentRightStructure = createRunStructure("",
    				pr, pRightIndex );
        	
        	pLeftReplacement.add(currentLeftStructure);
        	pRightReplacement.add(currentRightStructure);
        	
        	if (rd[x].kind() == RangeDifference.NOCHANGE) {
        		log.debug("NOCHANGE");
        		// These are part of the string LCS,
        		// (though they might not be part of the
        		//  XML LCS once we've added their rPr 
        		//  back in.)  
        		// This is where we focus our efforts.
        		
            	        		
        		// Process the words in rd[x] one word at a time
                for (int i=rd[x].leftStart(); // left and right are identical
                		 i<(rd[x].leftStart()+rd[x].leftLength()); i++) {

            		// Our objective is to ensure that both the
            		// left and right paragraphs end up with 
            		// matching w:r/w:t boundaries.
            		
            		// So when either of the existing paragraphs
            		// contains a boundary, this need to be inserted
            		// in both results
                	
                	String word = left.getLeaf(i);
                	
                	leftWordCounter++;
                	rightWordCounter++;
                	
//            		log.debug(word);
                	
                	if ( leftWordCounter < sum(leftCounts, 0, pLeftIndex)
                			&& rightWordCounter < sum(rightCounts, 0, pRightIndex) ) {
                		
                		// it is ok to insert into current w:t
                		addWord(currentLeftStructure, word);
                		addWord(currentRightStructure, word);                		
                		
                	} else {  
                		
//                		log.debug("Hit boundary");
                		
                		// which boundary have we hit?
                		if (leftWordCounter == sum(leftCounts, 0, pLeftIndex)
                				&& rightWordCounter	== sum(rightCounts, 0, pRightIndex) ) {
                			// Quite likely, for example, same formatting in each
                			
                			// We're now on to each paragraph's next w:t
                    		pLeftIndex++;
                    		pRightIndex++;
                			
                		} else if (leftWordCounter == sum(leftCounts, 0, pLeftIndex) ) {
                			
                			// We're now on to the left paragraph's next w:t
                    		pLeftIndex++;
                			
                		} else {
                		
                			// We're now on to the right paragraph's next w:t
                    		pRightIndex++;
                		}
                		
                		currentLeftStructure = createRunStructure(word,
                				pl, pLeftIndex );
                    	currentRightStructure = createRunStructure(word,
                				pr, pRightIndex );
                    	
                    	pLeftReplacement.add(currentLeftStructure);
                    	pRightReplacement.add(currentRightStructure);
                		
                	}
                	
                }        		        		
                
        	} else if (rd[x].kind() == RangeDifference.CHANGE) {
        		log.debug("CHANGE");
        		// These aren't part of the string LCS,
        		// (so they shouldn't be part of 
        		//  the XML LCS)
        		
        		// All we need to do is make sure that 
        		// the input is round tripped.
        		            	        		
        		// Left side: Process the words in rd[x] one word at a time
            	// NB, can't just copy existing runs into the output            	
        		log.debug(".. left side");
                for (int i=rd[x].leftStart(); 
                		 i<(rd[x].leftStart()+rd[x].leftLength()); i++) {
                	                	
                	String word = left.getLeaf(i);
//            		log.debug(word);
                	leftWordCounter++;
                	
                	if ( leftWordCounter < sum(leftCounts, 0, pLeftIndex) ) {
            			// it is ok to insert into left's current w:t
                		addWord(currentLeftStructure, word);
                	} else {                		
                		// boundary hit                			
            			// We're now on to the left paragraph's next w:t
                		pLeftIndex++;
                		currentLeftStructure = createRunStructure(word,
                				pl, pLeftIndex );
                    	pLeftReplacement.add(currentLeftStructure);
                	}
                	
                }        		        		
        		
        		// Right side
        		log.debug(".. right side");
                for (int i=rd[x].rightStart(); 
                		 i<(rd[x].rightStart()+rd[x].rightLength()); i++) {
                	
                	String word = right.getLeaf(i);
            		log.debug(word);
                	rightWordCounter++;
                	
                	if ( rightWordCounter < sum(rightCounts, 0, pRightIndex) ) {
                		// it is ok to insert into right's current w:t
                		addWord(currentRightStructure, word);                		
                	} else {                		
                		// boundary hit                			
            			// We're now on to the right paragraph's next w:t
                		pRightIndex++;
                    	currentRightStructure = createRunStructure(word,
                				pr, pRightIndex );
                    	pRightReplacement.add(currentRightStructure);
                	}                	
                }        		        		
        		
        	}
        	
        }
		
        
        org.docx4j.wml.P newLeftP = wmlFactory.createP();
        newLeftP.setPPr(pl.getPPr());
        newLeftP.getContent().addAll(pLeftReplacement);

        org.docx4j.wml.P newRightP = wmlFactory.createP();
        newRightP.setPPr(pr.getPPr());
        newRightP.getContent().addAll(pRightReplacement);
        
		log.debug("\n\n Left input \n\n" );
        log.debug(leftXmlOld) ;
        
        log.debug("\n\n New left side \n\n" );
        String leftXmlNew = org.docx4j.XmlUtils.marshaltoString(newLeftP, true, false);
        log.debug(leftXmlNew) ;

		log.debug("\n\n Right input \n\n" );
        log.debug(rightXmlOld) ;        
        
        log.debug("\n\n New right side \n\n" );
        String rightXmlNew = org.docx4j.XmlUtils.marshaltoString(newRightP, true, false);
        log.debug(rightXmlNew) ;
        
        log.debug("\n\n Difference \n\n" );
        
        String diffx = getDiffxOutput(leftXmlNew, rightXmlNew);
        //String diffx = getDiffxOutput(rightXmlNew, leftXmlNew);
        log.debug(diffx) ;

        log.info("\n\n <p> difference with pre-processing</p> \n\n" );
		try {
			StreamSource src = new StreamSource(new StringReader(diffx));
			transformDiffxOutputToWml(result, author, date, docPartRelsLeft,
					docPartRelsRight, src, mayHoldMoves(diffx));			
		} catch (RuntimeException exc) {
			throw exc;
		} catch (Exception exc) {
			throw new RuntimeException("Couldn't compare the paragraphs: " + exc.getMessage(), exc); // printed before 17.3.8
		}

		
		log.debug("\n\n Done!" );									
		
	}
	
	private static int sum( int[] array, int idx1, int idx2) {

    	StringBuilder debug = new StringBuilder();
    	
    	debug.append("{ ");

		int sum = 0;
		
		for (int i=idx1; i <= idx2; i++) {
	    	debug.append( array[i] + ", ");
			
			sum+=array[i];			
		}
    	debug.append("} = " + sum);
//    	System.out.println(debug);
		return sum;
		
	}
	
	/** Add a word to a w:r's existing w:t */ 
	private static void addWord(R r, String word) {
		
    	List runContent = r.getContent();
		    	
		for (Object o2 : runContent ) {	
			
			/* TODO - model assumes each w:r contains
			   only 1 w:t
			   
			   Check spec to see what the story is.
			   
			 */
			
			boolean found = false;
			
			if (o2 instanceof org.docx4j.wml.Text) {
					
					if (found) {
						log.debug("TODO: Handle multiple w:t in w:r!");
					}
					
					found = true;
					
					org.docx4j.wml.Text t = (org.docx4j.wml.Text)o2;
					
					String existingVal = t.getValue();
					
					t.setValue(existingVal + " " + word); // TODO smarter handling of spaces
					
			} else {
				log.debug(o2.getClass().getName());
			}
		}
		
		
		
	}

	
	private static org.docx4j.wml.R createRunStructure(String textVal,
			P existingP, int rIndex ) {

		org.docx4j.wml.R newR = wmlFactory.createR();
		org.docx4j.wml.Text newT = wmlFactory.createText();
		newR.getContent().add(newT);
		newT.setValue(textVal);
		newT.setSpace("preserve");
		org.docx4j.wml.RPr existingRPr = ((org.docx4j.wml.R)existingP.getContent().get(rIndex)).getRPr(); 
		if ( existingRPr !=null )
			newR.setRPr(existingRPr);
		return newR;
		
	}
	
	private static String toRangeString(StringComparator sc, int start, int length, boolean space) {
		
		// This method only exists for debug...
		
    	StringBuilder result = new StringBuilder();
        for (int x=start; x<(start+length); x++) {  
        	if (space) {
        		result.append(sc.getLeaf(x) + " ");
        	} else {
        		result.append(sc.getLeaf(x));
        	}
        }
		return result.toString();
	}
	
	protected static org.docx4j.wml.P loadParagraph(String filename) throws Exception {
		
		java.io.File f = new java.io.File(filename);
		java.io.InputStream is = new java.io.FileInputStream(f);
		JAXBContext jc = org.docx4j.jaxb.Context.jc;				
	    
		Unmarshaller u = jc.createUnmarshaller();
		
		//u.setSchema(org.docx4j.jaxb.WmlSchema.schema);
		u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
					
		return (org.docx4j.wml.P)u.unmarshal( is );
		
		
		
	}

    public static int[] getParagraphRunTextWordCounts(P p) {
    	
    	List<Object> children = p.getContent();
    	
    	int i=0;
    	int[] result = new int[children.size()]; // one for each w:r
    	
    	for (Object o : children) {
    	
	    	if ( o instanceof org.docx4j.wml.R ) {
	    		
	    		org.docx4j.wml.R r = (org.docx4j.wml.R)o;
		    	List runContent = r.getContent();
	    		
		    	result[i]=0;
		    	
				for (Object o2 : runContent ) {	
					
					/* TODO - model assumes each w:r contains
					   only 1 w:t
					   
					   Check spec to see what the story is.
					   
					 */
					
					boolean found = false;
					
					if (o2 instanceof jakarta.xml.bind.JAXBElement) {
	
						if (((JAXBElement) o2).getDeclaredType().getName().equals(
								"org.docx4j.wml.Text")) {
							
							if (found) {
								log.debug("TODO: Handle multiple w:t in w:r!");
							}
							
							found = true;
							
							// System.out.println("Found Text");
							org.docx4j.wml.Text t = (org.docx4j.wml.Text) ((JAXBElement) o2)
									.getValue();
							
							result[i] = getWordCount( t.getValue() ); 
							
						} else {
							log.debug(((JAXBElement) o2).getDeclaredType().getName());
						}
					} else {
						log.debug(o2.getClass().getName());
					}
				}
				
				i++;
	    		
	    	} else {
		    	log.debug("Encountered " + children.get(i).getClass().getName());	    	
		    	return null;
	    		
	    	}
    	}    	
    	
    	return result;
    	
    }

    
    private static int getWordCount(String sentence) {
    	
		/* 
		 * Need to convert leading and trailing spaces
		 * in order to get correct count.
		 * 
		 * 	'a'     1
			' a'    2
			'a '    1
			' b '   2
			' b c ' 3
			'b c'   2
			'b  c'  3  <-- and also double spaces here
			
		 * 
		 * trim takes care of leading and trailing.
		 */
    	
    	return sentence.trim().split("\\s").length;
    	
    		// TODO - handle cases of 2 spaces in a row, within the sentence
    		// via an improved regex
    	
    }
	
	
    public static String getRunString(org.docx4j.wml.P p, int i) {

    	StringBuilder result = new StringBuilder();
    	
    	List<Object> children = p.getContent();
    	
    	if ( children.get(i) instanceof org.docx4j.wml.R ) {
    		
    		org.docx4j.wml.R r = (org.docx4j.wml.R)children.get(i);
	    	List runContent = r.getContent();
    		
			for (Object o2 : runContent ) {					
				if (o2 instanceof jakarta.xml.bind.JAXBElement) {

					if (((JAXBElement) o2).getDeclaredType().getName().equals(
							"org.docx4j.wml.Text")) {
						// log.debug("Found Text");
						org.docx4j.wml.Text t = (org.docx4j.wml.Text) ((JAXBElement) o2)
								.getValue();
						result.append(t.getValue());
					} else {
						log.debug(((JAXBElement) o2).getDeclaredType().getName());
					}
				} else {
					log.debug(o2.getClass().getName());
				}
			}    		
    		
    	} else {
	    	log.debug("Encountered " + children.get(i).getClass().getName());	    	
	    	return null;
    		
    	}
    	
		return result.toString();
    	
    }
	
		
	private static String getDiffxOutput(String xml1, String xml2) {
		Reader xmlr1 = new StringReader(xml1);
		Reader xmlr2 = new StringReader(xml2);
		
		// output
		Writer out = new StringWriter();

		DiffConfig diffxConfig = Docx4jDriver.legacyConfig();

		try {
			Docx4jDriver.diff(toNode(xmlr1, true), toNode(xmlr2, true), out, diffxConfig);
				// The signature which takes Reader objects appears to be broken
			out.close();
		} catch (Exception exc) {
			throw new RuntimeException("diffx failed: " + exc.getMessage(), exc); // printed before 17.3.8, and null returned
		}
		
		return (out == null) ? null : out.toString();
	}

	/**
	 * Converts the reader to a node.
	 * 
	 * @param xml
	 *            The reader on the XML.
	 * @param isNSAware
	 *            Whether the factory should be namespace aware.
	 * 
	 * @return The corresponding node.
	 */
	private static Node toNode(Reader xml, boolean isNSAware) {
		// always namespace aware in docx4j
		try {
			Document document = XmlUtils.getNewDocumentBuilder().parse(new InputSource(xml));
			return document;
		} catch (Exception ex) {
			throw new RuntimeException("Couldn't parse the content to compare: " + ex.getMessage(), ex); // printed before 17.3.8, and null returned
		}
	}
	
    /* diffx treats each word as a token, and its output may
     * look like:
     * 
     *     <ins>Well,</ins><ins> </ins><ins>maybe</ins>
     * 
     * This method will change that to:
     * 
     *     <ins>Well, maybe</ins>
     */ 
    private static String combineAdjacent(XMLStreamReader reader) throws XMLStreamException
    {
        /* A more complex example:
         * 
<w:r><w:t>It<ins> </ins><ins>is</ins><ins> </ins><ins>good</ins> <ins>indeed</ins>
<del>would</del> <ins>very</ins><del>be</del> good to read paragraph 
spacing<ins> </ins><ins>properly</ins><ins> </ins><ins>I</ins><ins> </ins><ins>would</ins> <ins>say.</ins><del>property.</del></w:t></w:r>

            becomes 

<w:r><w:t>It<ins> is good</ins> <ins>indeed</ins>
<del>would</del> <ins>very</ins><del>be</del> good to read paragraph 
spacing<ins> properly I would</ins> <ins>say.</ins><del>property.</del></w:t></w:r>
         * 
         * 
         * 
         */

        String memory = null;

        
//        XmlWriterSettings settings = new XmlWriterSettings();
//        settings.OmitXmlDeclaration = true; // important!
//        settings.Encoding = Encoding.UTF8;
        java.io.StringWriter stringWriter = new java.io.StringWriter();

        XMLOutputFactory factory = XMLOutputFactory.newInstance();
        XMLStreamWriter writer = factory.createXMLStreamWriter(stringWriter);
        
        while ( reader.hasNext() ) {
        	
        	int event = reader.next();
        	        	
        	switch (event) {
        	
        		case XMLStreamConstants.END_ELEMENT: 

                    if (reader.getLocalName().equals("ins"))
                    {
                        memory = "ins";
                        // and don't write it 
                        // until we see what the next 
                        // element is
                    }
                    else if (reader.getLocalName().equals("del"))
                    {
                        memory = "del";
                    }
                    else
                    {
                    	writer.writeEndElement();
                    }
                    break;
           

                case XMLStreamConstants.START_ELEMENT:
                	
                    try {
						if (memory != null)
						{
						    // There is an </ins> (or </del>) we have just ignored

						    if (memory.equals(reader.getLocalName()))
						    {
						        // Hit </ins><ins> 
						        // This is the case where
						        // we don't write either of them ...
						        memory = null;
						        continue;
						    }
						    else
						    {
						        // This is a different node,
						        // so write the </ins>
						    	writer.writeEndElement();
						        memory = null;
						    }
						}
						if (reader.getNamespaceURI() == null ) {
							writer.writeStartElement(reader.getLocalName());
							
						} else {
							writer.writeStartElement(reader.getPrefix(), reader.getLocalName(), reader.getNamespaceURI());
						}
						for (int i=0; i<reader.getAttributeCount() ; i++ ) {
							
							if (reader.getAttributeNamespace(i)==null) {
								//log.debug("Writing " + reader.getLocalName() + "/@" + reader.getAttributeLocalName(i) );
								writer.writeAttribute(
										reader.getAttributeLocalName(i), 
										reader.getAttributeValue(i) );
							} else {
								writer.writeAttribute(
										reader.getAttributePrefix(i), 
										reader.getAttributeNamespace(i), 
										reader.getAttributeLocalName(i), 
										reader.getAttributeValue(i));
							}
						}
						for (int i=0; i<reader.getNamespaceCount() ; i++ ) {
							writer.writeNamespace(
									reader.getNamespacePrefix(i),
									reader.getNamespaceURI(i) );
						}
					} catch (XMLStreamException e) {
						throw new XMLStreamException("Issue at element: " + reader.getLocalName() + "\n",e);
					}
                    
                    break;

                case XMLStreamConstants.CHARACTERS:
                    if (memory != null)
                    {
                        // eg "</ins>HERE"
                    	writer.writeEndElement();
                        memory = null;
                    }
                    writer.writeCharacters(reader.getText());
                    break;


                case XMLStreamConstants.START_DOCUMENT:

                    writer.writeStartDocument();
                    break;

                case XMLStreamConstants.END_DOCUMENT:

                    writer.writeEndDocument();
                    break;
                    
                default:
                	
                	// Ignore 
            }

        }

        writer.flush();
        writer.close();
        
        return stringWriter.toString();
    }	

	/*String[] runtContents = "a".trim().split("\\s");
	System.out.println( "'a' " + runtContents.length );
	
	runtContents = " a".trim().split("\\s");
	System.out.println( "' a' " + runtContents.length );

	runtContents = "a ".trim().split("\\s");
	System.out.println( "'a ' " + runtContents.length );
	
	runtContents = " b ".trim().split("\\s");
	System.out.println( "' b ' " + runtContents.length );

	runtContents = " b c ".trim().split("\\s");
	System.out.println( "' b c ' " + runtContents.length );

	runtContents = "b c".trim().split("\\s");
	System.out.println( "'b c' " + runtContents.length );
	
	runtContents = "b  c".trim().split("\\s");
	System.out.println( "'b  c' " + runtContents.length );*/
    
	public static void main(String[] args) throws Exception {
		
		// Result format
		Writer diffxResult = new StringWriter();

		// Run the diff
		try {
			
			XMLInputFactory inputFactory = XMLInputFactory.newInstance();
			inputFactory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
			inputFactory.setProperty(XMLInputFactory.SUPPORT_DTD, false); // a DTD is merely ignored, its presence doesn't cause an exception
			
			//java.io.InputStream is = new java.io.ByteArrayInputStream(naive.getBytes("UTF-8"));
			String simplified = combineAdjacent(
					inputFactory.createXMLStreamReader(new FileInputStream(new File("tmp_adj.xml"))) );
			
			System.out.println("Done");
		} catch (Exception exc) {
			exc.printStackTrace();
			diffxResult = null;
		}
	}

    

}
