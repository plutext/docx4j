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
package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.CTEndnotes;
import org.docx4j.wml.CTFootnotes;
import org.docx4j.wml.CTFtnEdn;
import org.docx4j.wml.CTFtnEdnRef;
import org.docx4j.wml.Drawing;
import org.docx4j.wml.ObjectFactory;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.Text;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * A footnote's and an endnote's relationships are the notes part's: a picture or a hyperlink in a note is looked up
 * there, by both routes. Until 17.3.7 the main document stayed the conversion's current part in a note, so a note's
 * relationship id was looked up in the main document's relationships: its picture was lost (the main document's rId1
 * is its styles part), its hyperlink went nowhere. A diagram in a note is SmartArtFoTest's; probes cr082-notes
 * (CR-082-notes/phase1-findings.md §4).
 */
public class NoteRelationshipsFoTest extends AbstractXSLFOTest {

	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
	private static final ObjectFactory F = Context.getWmlObjectFactory();
	private static final int[] PATHWAYS = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static String pathway(int flags) {
		return (flags == Docx4J.FLAG_NONE ? "visitor" : "XSLT") + ": ";
	}

	static byte[] png(Color c) throws Exception {
		BufferedImage img = new BufferedImage(48, 24, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setColor(c);
		g.fillRect(0, 0, 48, 24);
		g.dispose();
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(img, "png", bos);
		return bos.toByteArray();
	}

	static P para(String text) {
		P p = F.createP();
		R r = F.createR();
		Text t = F.createText();
		t.setValue(text);
		t.setSpace("preserve");
		r.getContent().add(t);
		p.getContent().add(r);
		return p;
	}

	static P picture(WordprocessingMLPackage pkg, Part host, Color c, int id) throws Exception {
		BinaryPartAbstractImage img = BinaryPartAbstractImage.createImagePart(pkg, host, png(c));
		P p = F.createP();
		R r = F.createR();
		Drawing d = F.createDrawing();
		d.getAnchorOrInline().add(img.createImageInline("p" + id, "picture " + id, id, id + 1, 1440L, false));
		r.getContent().add(d);
		p.getContent().add(r);
		return p;
	}

	/** A VML picture (w:pict/v:shape/v:imagedata), its image this part's */
	static P vmlPicture(WordprocessingMLPackage pkg, Part host, Color c) throws Exception {
		BinaryPartAbstractImage img = BinaryPartAbstractImage.createImagePart(pkg, host, png(c));
		String id = null;
		for (Relationship r : host.getRelationshipsPart().getRelationships().getRelationship()) {
			if (img.getPartName().getName().endsWith(r.getTarget().replace("../", ""))) id = r.getId();
		}
		return (P) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:p xmlns:w=\"" + W + "\" xmlns:v=\"urn:schemas-microsoft-com:vml\""
				+ " xmlns:o=\"urn:schemas-microsoft-com:office:office\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
				+ "<w:r><w:pict><v:shape id=\"_x0000_i1025\" style=\"width:48pt;height:24pt\">"
				+ "<v:imagedata r:id=\"" + id + "\" o:title=\"\"/></v:shape></w:pict></w:r></w:p>"));
	}

	static P link(Part host, String url) throws Exception {
		Relationship rel = new org.docx4j.relationships.ObjectFactory().createRelationship();
		rel.setType(org.docx4j.openpackaging.parts.relationships.Namespaces.HYPERLINK);
		rel.setTarget(url);
		rel.setTargetMode("External");
		host.getRelationshipsPart().addRelationship(rel);
		P p = para("Its link: ");
		P.Hyperlink h = F.createPHyperlink();
		h.setId(rel.getId());
		R r = F.createR();
		Text t = F.createText();
		t.setValue(url);
		r.getContent().add(t);
		h.getContent().add(r);
		p.getContent().add(h);
		return p;
	}

	private static final String SEPARATORS = "<w:%1$s w:type=\"separator\" w:id=\"-1\"><w:p><w:r><w:separator/></w:r></w:p></w:%1$s>"
			+ "<w:%1$s w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:%1$s>";

	/**
	 * The body's picture and link, then a paragraph with a footnote and one with an endnote, each note holding a picture
	 * and a link of its notes part's (the footnote a VML picture too): each its part's rId1, where the main document's
	 * rId1 is its styles part
	 */
	static WordprocessingMLPackage doc() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		FootnotesPart fp = new FootnotesPart();
		fp.setJaxbElement((CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnotes xmlns:w=\"" + W + "\">"
				+ String.format(SEPARATORS, "footnote") + "</w:footnotes>")));
		mdp.addTargetPart(fp);
		EndnotesPart ep = new EndnotesPart();
		ep.setJaxbElement((CTEndnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:endnotes xmlns:w=\"" + W + "\">"
				+ String.format(SEPARATORS, "endnote") + "</w:endnotes>")));
		mdp.addTargetPart(ep);
		mdp.getContent().add(picture(pkg, mdp, Color.BLUE, 1));
		mdp.getContent().add(link(mdp, "https://example.invalid/BODY"));
		note(mdp, false, picture(pkg, fp, Color.RED, 3), link(fp, "https://example.invalid/FOOTNOTE"), vmlPicture(pkg, fp, Color.ORANGE));
		note(mdp, true, picture(pkg, ep, Color.GREEN, 5), link(ep, "https://example.invalid/ENDNOTE"));
		return pkg;
	}

	private static void note(MainDocumentPart mdp, boolean endnote, P... content) {
		P body = para(endnote ? "A paragraph with an endnote." : "A paragraph with a footnote.");
		R ref = F.createR();
		CTFtnEdnRef fr = F.createCTFtnEdnRef();
		fr.setId(BigInteger.ONE);
		ref.getContent().add(endnote ? F.createREndnoteReference(fr) : F.createRFootnoteReference(fr));
		body.getContent().add(ref);
		mdp.getContent().add(body);
		CTFtnEdn note = F.createCTFtnEdn();
		note.setId(BigInteger.ONE);
		P first = F.createP();
		R num = F.createR();
		num.getContent().add(endnote ? F.createREndnoteRef() : F.createRFootnoteRef());
		first.getContent().add(num);
		note.getContent().add(first);
		for (P p : content) note.getContent().add(p);
		if (endnote) mdp.getEndNotesPart().getJaxbElement().getEndnote().add(note);
		else mdp.getFootnotesPart().getJaxbElement().getFootnote().add(note);
	}

	private static org.w3c.dom.Document fo(WordprocessingMLPackage pkg, int flags) throws Exception {
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(baos.toByteArray()));
	}

	@Test
	public void aNotesPictureIsItsNotesParts() throws Exception {
		for (int flags : PATHWAYS) {
			org.w3c.dom.Document fo = fo(doc(), flags);
			NodeList g = fo.getElementsByTagNameNS(FO, "external-graphic");
			assertEquals(pathway(flags), 4, g.getLength());
			List<String> srcs = new ArrayList<String>();
			for (int i = 0; i < g.getLength(); i++) {
				String src = ((Element) g.item(i)).getAttribute("src");
				assertFalse(pathway(flags) + "picture " + i + " has no source", src.isEmpty());
				srcs.add(src);
			}
			// four pictures, four images: the notes' aren't the body's
			assertEquals(pathway(flags) + srcs, 4, new java.util.HashSet<String>(srcs).size());
			// the footnote's two (DrawingML and VML) inside the fo:footnote
			NodeList notes = fo.getElementsByTagNameNS(FO, "footnote-body");
			assertEquals(pathway(flags), 1, notes.getLength());
			assertEquals(pathway(flags), 2, ((Element) notes.item(0)).getElementsByTagNameNS(FO, "external-graphic").getLength());
		}
	}

	/**
	 * A numbered paragraph in a footnote counts in the footnotes part's own story (CR-014 P7), by both routes: the
	 * notes part is current, and the story falls back to it. The visitor entered the story itself before 17.3.7; the
	 * XSLT numbered a note's list items in the body's counters, and so moved the body's own on.
	 */
	@Test
	public void aNotesListCountsInTheNotesOwnStory() throws Exception {
		String w = "xmlns:w=\"" + W + "\"";
		for (int flags : PATHWAYS) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart ndp
					= new org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart();
			ndp.setJaxbElement((org.docx4j.wml.Numbering) XmlUtils.unmarshalString("<w:numbering " + w + ">"
					+ "<w:abstractNum w:abstractNumId=\"0\"><w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/>"
					+ "<w:lvlText w:val=\"%1.\"/><w:lvlJc w:val=\"left\"/><w:pPr><w:ind w:left=\"720\" w:hanging=\"360\"/></w:pPr></w:lvl></w:abstractNum>"
					+ "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"0\"/></w:num></w:numbering>"));
			pkg.getMainDocumentPart().addTargetPart(ndp);
			String item = "<w:pPr><w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr></w:pPr>";
			pkg.getMainDocumentPart().setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString("<w:document " + w + "><w:body>"
					+ "<w:p>" + item + "<w:r><w:t>BODY ONE</w:t></w:r><w:r><w:footnoteReference w:id=\"1\"/></w:r></w:p>"
					+ "<w:p>" + item + "<w:r><w:t>BODY TWO</w:t></w:r></w:p></w:body></w:document>"));
			FootnotesPart fp = new FootnotesPart();
			fp.setJaxbElement((CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnotes " + w + ">"
					+ String.format(SEPARATORS, "footnote")
					+ "<w:footnote w:id=\"1\"><w:p><w:r><w:footnoteRef/></w:r><w:r><w:t xml:space=\"preserve\"> Note.</w:t></w:r></w:p>"
					+ "<w:p>" + item + "<w:r><w:t>NOTE ITEM</w:t></w:r></w:p></w:footnote></w:footnotes>")));
			pkg.getMainDocumentPart().addTargetPart(fp);
			org.w3c.dom.Document fo = fo(pkg, flags);
			StringBuilder body = new StringBuilder(), note = new StringBuilder();
			NodeList labels = fo.getElementsByTagNameNS(FO, "list-item-label");
			for (int i = 0; i < labels.getLength(); i++) {
				boolean inNote = false;
				for (org.w3c.dom.Node n = labels.item(i); n != null; n = n.getParentNode()) {
					if ("footnote-body".equals(n.getLocalName())) inNote = true;
				}
				(inNote ? note : body).append(labels.item(i).getTextContent().trim()).append(' ');
			}
			assertEquals(pathway(flags), "1.", note.toString().trim());
			// the body's own: before 17.3.7 the XSLT's note, converted inside the first item before its label was
			// numbered, took the body's "1.", and the items were "2." and "3."
			assertEquals(pathway(flags), "1. 2.", body.toString().trim());
		}
	}

	@Test
	public void aNotesHyperlinkIsItsNotesParts() throws Exception {
		for (int flags : PATHWAYS) {
			org.w3c.dom.Document fo = fo(doc(), flags);
			NodeList links = fo.getElementsByTagNameNS(FO, "basic-link");
			StringBuilder targets = new StringBuilder();
			for (int i = 0; i < links.getLength(); i++) targets.append(((Element) links.item(i)).getAttribute("external-destination")).append(' ');
			for (String s : new String[] { "BODY", "FOOTNOTE", "ENDNOTE" }) {
				assertTrue(pathway(flags) + s + " in " + targets, targets.indexOf("example.invalid/" + s) >= 0);
			}
		}
	}
}
