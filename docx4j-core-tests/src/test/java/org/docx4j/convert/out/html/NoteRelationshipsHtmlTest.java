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
package org.docx4j.convert.out.html;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.HTMLSettings;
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

/**
 * In HTML, a footnote's and an endnote's relationships are the notes part's: a picture or a hyperlink in a note is
 * looked up there, by both routes (NoteRelationshipsFoTest's, for PDF). Until 17.3.7 the main document stayed the conversion's current part in a note, so a note's
 * relationship id was looked up in the main document's relationships: its picture was lost (the main document's rId1
 * is its styles part), its hyperlink went nowhere. A diagram in a note is SmartArtFoTest's; probes cr082-notes
 * (CR-082-notes/phase1-findings.md §4).
 */
public class NoteRelationshipsHtmlTest {

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
	private static final ObjectFactory F = Context.getWmlObjectFactory();
	private static final int[] PATHWAYS = { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static String pathway(int flags) {
		return (flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT" : "visitor") + ": ";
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
	 * and a link of its notes part's: each its part's rId1, where the main document's rId1 is its styles part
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
		note(mdp, false, picture(pkg, fp, Color.RED, 3), link(fp, "https://example.invalid/FOOTNOTE"));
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

	private static String html(WordprocessingMLPackage pkg, int flags) throws Exception {
		HTMLSettings settings = Docx4J.createHTMLSettings();
		settings.setOpcPackage(pkg);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toHTML(settings, baos, flags);
		return new String(baos.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
	}

	@Test
	public void aNotesPictureIsItsNotesParts() throws Exception {
		for (int flags : PATHWAYS) {
			String html = html(doc(), flags);
			java.util.regex.Matcher m = java.util.regex.Pattern.compile("<img\\b[^>]*\\bsrc=\"([^\"]*)\"").matcher(html);
			List<String> srcs = new ArrayList<String>();
			while (m.find()) srcs.add(m.group(1));
			assertEquals(pathway(flags) + srcs, 3, srcs.size());
			for (String src : srcs) assertFalse(pathway(flags) + "a picture with no source", src.isEmpty());
			// three pictures, three images: the notes' aren't the body's
			assertEquals(pathway(flags), 3, new java.util.HashSet<String>(srcs).size());
		}
	}

	@Test
	public void aNotesHyperlinkIsItsNotesParts() throws Exception {
		for (int flags : PATHWAYS) {
			String html = html(doc(), flags);
			for (String s : new String[] { "BODY", "FOOTNOTE", "ENDNOTE" }) {
				assertTrue(pathway(flags) + s, html.contains("href=\"https://example.invalid/" + s + "\""));
			}
		}
	}
}
