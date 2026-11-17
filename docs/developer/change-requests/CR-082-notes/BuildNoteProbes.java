/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j. Apache License, Version 2.0.
 */
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.math.BigInteger;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.dml.wordprocessingDrawing.Inline;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.*;

/**
 * Scratch (CR-082 phase 3 groundwork, Jason 2026-11-17 "fix diagram/picture in footnote/endnote - probe first"):
 * probe files with a picture, a VML picture, hyperlinks, a chart and a SmartArt diagram in a footnote or endnote, each
 * related from the notes part, as Word writes them. BuildNoteProbes OUTDIR sa33.word.docx bar-chart.docx
 */
public class BuildNoteProbes {

	static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
	static final ObjectFactory F = Context.getWmlObjectFactory();

	public static void main(String[] args) throws Exception {
		File out = new File(args[0]);
		out.mkdirs();
		picture(new File(out, "fe10-fn-picture.docx"), false);
		picture(new File(out, "fe11-en-picture.docx"), true);
		vmlPicture(new File(out, "fe12-fn-vml-picture.docx"));
		hyperlinks(new File(out, "fe13-notes-hyperlink.docx"));
		chart(new File(out, "fe14-fn-chart.docx"), new File(args[2]));
		smartArtEndnote(new File(out, "fe15-en-smartart.docx"), new File(args[1]));
	}

	static byte[] png(Color c, String label) throws Exception {
		BufferedImage img = new BufferedImage(192, 96, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setColor(c);
		g.fillRect(0, 0, 192, 96);
		g.setColor(Color.WHITE);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
		g.drawString(label, 12, 60);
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

	/** A document with footnotes and endnotes parts, Word's separators in each */
	static WordprocessingMLPackage pkg() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		FootnotesPart fp = new FootnotesPart();
		fp.setJaxbElement((CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnotes xmlns:w=\"" + W + "\">"
				+ "<w:footnote w:type=\"separator\" w:id=\"-1\"><w:p><w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr><w:r><w:separator/></w:r></w:p></w:footnote>"
				+ "<w:footnote w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>"
				+ "</w:footnotes>")));
		mdp.addTargetPart(fp);
		EndnotesPart ep = new EndnotesPart();
		ep.setJaxbElement((CTEndnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:endnotes xmlns:w=\"" + W + "\">"
				+ "<w:endnote w:type=\"separator\" w:id=\"-1\"><w:p><w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr><w:r><w:separator/></w:r></w:p></w:endnote>"
				+ "<w:endnote w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr><w:r><w:continuationSeparator/></w:r></w:p></w:endnote>"
				+ "</w:endnotes>")));
		mdp.addTargetPart(ep);
		return pkg;
	}

	/** A body paragraph with a note reference, and the note itself with these paragraphs after its number */
	static void note(WordprocessingMLPackage pkg, boolean endnote, int id, String bodyText, List<Object> content) throws Exception {
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		P body = para(bodyText);
		R ref = F.createR();
		RPr rpr = F.createRPr();
		CTVerticalAlignRun va = F.createCTVerticalAlignRun();
		va.setVal(org.docx4j.wml.STVerticalAlignRun.SUPERSCRIPT);
		rpr.setVertAlign(va);
		ref.setRPr(rpr);
		CTFtnEdnRef fr = F.createCTFtnEdnRef();
		fr.setId(BigInteger.valueOf(id));
		ref.getContent().add(endnote ? F.createREndnoteReference(fr) : F.createRFootnoteReference(fr));
		body.getContent().add(ref);
		mdp.getContent().add(body);

		CTFtnEdn note = F.createCTFtnEdn();
		note.setId(BigInteger.valueOf(id));
		P first = F.createP();
		R num = F.createR();
		RPr nrpr = F.createRPr();
		CTVerticalAlignRun nva = F.createCTVerticalAlignRun();
		nva.setVal(org.docx4j.wml.STVerticalAlignRun.SUPERSCRIPT);
		nrpr.setVertAlign(nva);
		num.setRPr(nrpr);
		num.getContent().add(endnote ? F.createREndnoteRef() : F.createRFootnoteRef());
		first.getContent().add(num);
		R sp = F.createR();
		Text t = F.createText();
		t.setValue(" " + (endnote ? "Endnote" : "Footnote") + " " + id + ".");
		t.setSpace("preserve");
		sp.getContent().add(t);
		first.getContent().add(sp);
		note.getContent().add(first);
		note.getContent().addAll(content);
		if (endnote) mdp.getEndNotesPart().getJaxbElement().getEndnote().add(note);
		else mdp.getFootnotesPart().getJaxbElement().getFootnote().add(note);
	}

	static P drawingPara(Inline inline) {
		P p = F.createP();
		R r = F.createR();
		Drawing d = F.createDrawing();
		d.getAnchorOrInline().add(inline);
		r.getContent().add(d);
		p.getContent().add(r);
		return p;
	}

	/** fe10/fe11: the body's own picture (blue, BODY) first, then a note holding another (red, NOTE), related from the notes part */
	static void picture(File f, boolean endnote) throws Exception {
		WordprocessingMLPackage pkg = pkg();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		mdp.getContent().add(para("The body's own picture, BODY in blue:"));
		BinaryPartAbstractImage bodyImg = BinaryPartAbstractImage.createImagePart(pkg, mdp, png(new Color(0x1F4E79), "BODY"));
		mdp.getContent().add(drawingPara(bodyImg.createImageInline("body", "BODY", 1, 2, 2880L, false)));
		Part notes = endnote ? mdp.getEndNotesPart() : mdp.getFootnotesPart();
		BinaryPartAbstractImage noteImg = BinaryPartAbstractImage.createImagePart(pkg, notes, png(new Color(0xC00000), "NOTE"));
		note(pkg, endnote, 1, "A paragraph whose " + (endnote ? "endnote" : "footnote") + " holds a picture, NOTE in red.",
				java.util.Arrays.<Object>asList(drawingPara(noteImg.createImageInline("note", "NOTE", 3, 4, 2880L, false))));
		mdp.getContent().add(para("The end of the body."));
		pkg.save(f);
		System.out.println(f.getName() + ": the body's picture " + rel(mdp, bodyImg) + ", the note's " + rel(notes, noteImg));
	}

	static String rel(Part host, Part target) {
		for (Relationship r : host.getRelationshipsPart().getRelationships().getRelationship()) {
			if (target.getPartName().getName().endsWith(r.getTarget().replace("../", ""))) return r.getId();
		}
		return "?";
	}

	/** fe12: a VML picture (w:pict/v:shape/v:imagedata) in a footnote */
	static void vmlPicture(File f) throws Exception {
		WordprocessingMLPackage pkg = pkg();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		mdp.getContent().add(para("The body's own picture, BODY in blue:"));
		BinaryPartAbstractImage bodyImg = BinaryPartAbstractImage.createImagePart(pkg, mdp, png(new Color(0x1F4E79), "BODY"));
		mdp.getContent().add(drawingPara(bodyImg.createImageInline("body", "BODY", 1, 2, 2880L, false)));
		FootnotesPart fp = mdp.getFootnotesPart();
		BinaryPartAbstractImage noteImg = BinaryPartAbstractImage.createImagePart(pkg, fp, png(new Color(0x00B050), "VML"));
		String id = rel(fp, noteImg);
		P vml = (P) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:p xmlns:w=\"" + W + "\" xmlns:v=\"urn:schemas-microsoft-com:vml\""
				+ " xmlns:o=\"urn:schemas-microsoft-com:office:office\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
				+ "<w:r><w:pict><v:shapetype id=\"_x0000_t75\" coordsize=\"21600,21600\" o:spt=\"75\" o:preferrelative=\"t\""
				+ " path=\"m@4@5l@4@11@9@11@9@5xe\" filled=\"f\" stroked=\"f\"><v:stroke joinstyle=\"miter\"/><v:path o:extrusionok=\"f\""
				+ " gradientshapeok=\"t\" o:connecttype=\"rect\"/><o:lock v:ext=\"edit\" aspectratio=\"t\"/></v:shapetype>"
				+ "<v:shape id=\"_x0000_i1025\" type=\"#_x0000_t75\" style=\"width:144pt;height:72pt\">"
				+ "<v:imagedata r:id=\"" + id + "\" o:title=\"\"/></v:shape></w:pict></w:r></w:p>"));
		note(pkg, false, 1, "A paragraph whose footnote holds a VML picture, VML in green.", java.util.Arrays.<Object>asList(vml));
		mdp.getContent().add(para("The end of the body."));
		pkg.save(f);
		System.out.println(f.getName() + ": the body's picture " + rel(mdp, bodyImg) + ", the note's " + id);
	}

	/** fe13: an external hyperlink in a footnote and one in an endnote, each its notes part's relationship; one in the body */
	static void hyperlinks(File f) throws Exception {
		WordprocessingMLPackage pkg = pkg();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		P bodyLink = para("The body's link: ");
		bodyLink.getContent().add(link(mdp, "https://example.com/BODY", "example.com/BODY"));
		mdp.getContent().add(bodyLink);
		P fl = para("Its link: ");
		fl.getContent().add(link(mdp.getFootnotesPart(), "https://example.com/FOOTNOTE", "example.com/FOOTNOTE"));
		note(pkg, false, 1, "A paragraph whose footnote holds a hyperlink.", java.util.Arrays.<Object>asList(fl));
		P el = para("Its link: ");
		el.getContent().add(link(mdp.getEndNotesPart(), "https://example.com/ENDNOTE", "example.com/ENDNOTE"));
		note(pkg, true, 1, "A paragraph whose endnote holds a hyperlink.", java.util.Arrays.<Object>asList(el));
		pkg.save(f);
		System.out.println(f.getName());
	}

	static P.Hyperlink link(Part host, String url, String text) throws Exception {
		org.docx4j.relationships.ObjectFactory rf = new org.docx4j.relationships.ObjectFactory();
		Relationship rel = rf.createRelationship();
		rel.setType(org.docx4j.openpackaging.parts.relationships.Namespaces.HYPERLINK);
		rel.setTarget(url);
		rel.setTargetMode("External");
		host.getRelationshipsPart().addRelationship(rel);
		P.Hyperlink h = F.createPHyperlink();
		h.setId(rel.getId());
		R r = F.createR();
		RPr rpr = F.createRPr();
		RStyle rs = F.createRStyle();
		rs.setVal("Hyperlink");
		rpr.setRStyle(rs);
		r.setRPr(rpr);
		Text t = F.createText();
		t.setValue(text);
		r.getContent().add(t);
		h.getContent().add(r);
		return h;
	}

	/** fe14: Word's default bar chart moved into a footnote: its chart part (and the chart's own parts) related from the footnotes part */
	static void chart(File f, File chartDocx) throws Exception {
		WordprocessingMLPackage src = WordprocessingMLPackage.load(chartDocx);
		MainDocumentPart smdp = src.getMainDocumentPart();
		// the inline holding the chart, and its chart part
		P chartPara = null;
		for (Object o : smdp.getContent()) if (XmlUtils.marshaltoString(o).contains("c:chart")) chartPara = (P) o;
		String xml = XmlUtils.marshaltoString(chartPara);
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("c:chart[^>]*r:id=\"([^\"]+)\"").matcher(xml);
		m.find();
		String oldId = m.group(1);
		Part chartPart = smdp.getRelationshipsPart().getPart(oldId);
		// the source's body becomes: BEFORE, a paragraph with a footnote holding the chart, AFTER
		smdp.getContent().clear();
		FootnotesPart fp = new FootnotesPart();
		fp.setJaxbElement((CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnotes xmlns:w=\"" + W + "\">"
				+ "<w:footnote w:type=\"separator\" w:id=\"-1\"><w:p><w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr><w:r><w:separator/></w:r></w:p></w:footnote>"
				+ "<w:footnote w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>"
				+ "</w:footnotes>")));
		smdp.addTargetPart(fp);
		smdp.getRelationshipsPart().removeRelationship(smdp.getRelationshipsPart().getRelationshipByID(oldId));
		Relationship nr = fp.addTargetPart(chartPart, org.docx4j.openpackaging.parts.relationships.RelationshipsPart.AddPartBehaviour.REUSE_EXISTING);
		P moved = (P) XmlUtils.unwrap(XmlUtils.unmarshalString(xml.replace("r:id=\"" + oldId + "\"", "r:id=\"" + nr.getId() + "\"")));
		note(src, false, 1, "A paragraph whose footnote holds Word's default bar chart.", java.util.Arrays.<Object>asList(moved));
		smdp.getContent().add(para("The end of the body."));
		src.save(f);
		System.out.println(f.getName() + ": the chart " + nr.getId() + " of the footnotes part");
	}

	/** fe15: sa33's footnote diagram moved into an endnote: the footnote's paragraph and its five parts, related from the endnotes part */
	static void smartArtEndnote(File f, File sa33) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(sa33);
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		FootnotesPart fp = mdp.getFootnotesPart();
		CTFtnEdn fn = null;
		for (CTFtnEdn n : fp.getJaxbElement().getFootnote()) if (n.getType() == null || n.getType() == STFtnEdn.NORMAL) fn = n;
		StringBuilder all = new StringBuilder();
		java.util.List<String> paras = new java.util.ArrayList<String>();
		for (Object o : fn.getContent()) {
			String px = XmlUtils.marshaltoString(o);
			paras.add(px);
			all.append(px);
		}
		String xml = all.toString();
		EndnotesPart ep = new EndnotesPart();
		ep.setJaxbElement((CTEndnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:endnotes xmlns:w=\"" + W + "\">"
				+ "<w:endnote w:type=\"separator\" w:id=\"-1\"><w:p><w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr><w:r><w:separator/></w:r></w:p></w:endnote>"
				+ "<w:endnote w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr><w:r><w:continuationSeparator/></w:r></w:p></w:endnote>"
				+ "</w:endnotes>")));
		// Word's save has an endnotes part already, its separators alone
		if (mdp.getEndNotesPart() != null) ep = mdp.getEndNotesPart();
		else mdp.addTargetPart(ep);
		// each of the footnote's relationships, the same part related from the endnotes part with the same id
		for (Relationship r : new java.util.ArrayList<Relationship>(fp.getRelationshipsPart().getRelationships().getRelationship())) {
			Part target = fp.getRelationshipsPart().getPart(r);
			if (target != null && xml.contains("\"" + r.getId() + "\"")) {
				ep.addTargetPart(target, org.docx4j.openpackaging.parts.relationships.RelationshipsPart.AddPartBehaviour.REUSE_EXISTING, r.getId());
			}
		}
		// the drawing part is named by the data part's dataModelExt relId, a relationship of the host
		for (Relationship r : new java.util.ArrayList<Relationship>(fp.getRelationshipsPart().getRelationships().getRelationship())) {
			Part target = fp.getRelationshipsPart().getPart(r);
			if (target instanceof org.docx4j.openpackaging.parts.DrawingML.DiagramDrawingPart && ep.getRelationshipsPart().getRelationshipByID(r.getId()) == null) {
				ep.addTargetPart(target, org.docx4j.openpackaging.parts.relationships.RelationshipsPart.AddPartBehaviour.REUSE_EXISTING, r.getId());
			}
		}
		CTFtnEdn en = F.createCTFtnEdn();
		en.setId(fn.getId());
		for (String px : paras) {
			String e = px.replace("w:footnoteRef", "w:endnoteRef").replace("FootnoteText", "EndnoteText").replace("FootnoteReference", "EndnoteReference");
			en.getContent().add(XmlUtils.unwrap(XmlUtils.unmarshalString(e)));
		}
		ep.getJaxbElement().getEndnote().add(en);
		// the footnote goes (its relationships stay, unused); the body's reference becomes an endnote's
		fp.getJaxbElement().getFootnote().remove(fn);
		String body = XmlUtils.marshaltoString(mdp.getJaxbElement());
		body = body.replace("w:footnoteReference", "w:endnoteReference").replace("\"FootnoteReference\"", "\"EndnoteReference\"");
		mdp.setJaxbElement((Document) XmlUtils.unwrap(XmlUtils.unmarshalString(body)));
		pkg.save(f);
		System.out.println(f.getName() + ": endnote relationships " + ep.getRelationshipsPart().getRelationships().getRelationship().size());
	}
}
