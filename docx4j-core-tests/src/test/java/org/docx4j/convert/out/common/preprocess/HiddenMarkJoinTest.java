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
package org.docx4j.convert.out.common.preprocess;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.convert.out.common.HiddenText;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.CTFootnotes;
import org.docx4j.wml.CTRel;
import org.docx4j.wml.Document;
import org.docx4j.wml.Hdr;
import org.docx4j.wml.HdrFtrRef;
import org.docx4j.wml.HeaderReference;
import org.docx4j.wml.ObjectFactory;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.RPr;
import org.docx4j.wml.Style;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.junit.After;
import org.junit.Test;

/**
 * The join at a hidden paragraph mark (CR-092), on the cases of Word rounds hidepara2 and hidepara3 (Word 365,
 * 28 November 2026): what the step leaves in the package it is given. The exporters' side is HiddenTextTest
 * (docx4j-export-fo-tests) and HtmlHiddenTextTest.
 */
public class HiddenMarkJoinTest {

	private static final String W = "xmlns:w=\"" + Namespaces.NS_WORD12 + "\"";
	private static final String HIDE = "<w:vanish/>";

	@After
	public void reset() {
		Docx4jProperties.setProperty(HiddenText.PROPERTY_NAME, false);
	}

	private static String run(String text) {
		return "<w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	private static String p(String text) {
		return "<w:p>" + run(text) + "</w:p>";
	}

	private static String para(String pPr, String markRPr, String runs) {
		return "<w:p><w:pPr>" + pPr + (markRPr.isEmpty() ? "" : "<w:rPr>" + markRPr + "</w:rPr>") + "</w:pPr>" + runs + "</w:p>";
	}

	private static String markHidden(String text) {
		return para("", HIDE, run(text));
	}

	private static String whollyHidden(String text) {
		return para("", HIDE, "<w:r><w:rPr>" + HIDE + "</w:rPr><w:t>" + text + "</w:t></w:r>");
	}

	private static WordprocessingMLPackage pkg(String blocks) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + blocks + "</w:body></w:document>"));
		return pkg;
	}

	private static void style(WordprocessingMLPackage pkg, String xml) throws Exception {
		pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().add(
				(Style) XmlUtils.unmarshalString(xml.replaceFirst("<w:style ", "<w:style " + W + " ")));
	}

	/** The text of each paragraph of a block list, in order, with "|" for a paragraph that draws nothing (an empty
	 *  one whose mark is hidden). */
	private static List<String> paragraphs(List<Object> blocks) {
		List<String> out = new ArrayList<String>();
		for (Object o : blocks) {
			Object u = XmlUtils.unwrap(o);
			if (!(u instanceof P)) continue;
			P p = (P) u;
			String text = textOf(p);
			boolean hiddenMark = p.getPPr() != null && p.getPPr().getRPr() != null && p.getPPr().getRPr().getVanish() != null
					&& p.getPPr().getRPr().getVanish().isVal();
			out.add(text.isEmpty() && hiddenMark ? "|" : text);
		}
		return out;
	}

	private static String textOf(Object o) {
		final StringBuilder sb = new StringBuilder();
		new TraversalUtil(o, new TraversalUtil.CallbackImpl() {
			@Override
			public List<Object> apply(Object x) {
				if (x instanceof org.docx4j.wml.Text) sb.append(((org.docx4j.wml.Text) x).getValue());
				return null;
			}
		});
		return sb.toString();
	}

	private static List<String> body(WordprocessingMLPackage pkg) {
		return paragraphs(pkg.getMainDocumentPart().getContent());
	}

	private static P paragraph(WordprocessingMLPackage pkg, int i) {
		return (P) XmlUtils.unwrap(pkg.getMainDocumentPart().getContent().get(i));
	}

	/** J1, J3: A's hidden mark joins A to B, and a chain joins all three; B's number and C's are left to count. */
	@Test
	public void joinsAndChains() throws Exception {
		WordprocessingMLPackage pkg = pkg(markHidden("J1 A") + p("J1 B")
				+ markHidden("J3 A") + markHidden("J3 B") + p("J3 C") + p("after"));
		assertEquals(3, HiddenMarkJoin.process(pkg));
		assertEquals("[J1 AJ1 B, |, J3 AJ3 BJ3 C, |, |, after]", body(pkg).toString());
	}

	/** J2: the joined paragraph keeps A's properties and takes B's space after; each run keeps its size. */
	@Test
	public void theFirstsPropertiesTheLastsSpaceAfter() throws Exception {
		WordprocessingMLPackage pkg = pkg(
				para("<w:spacing w:before=\"480\" w:after=\"0\"/><w:ind w:left=\"1440\"/><w:jc w:val=\"center\"/>", HIDE,
						"<w:r><w:rPr><w:sz w:val=\"20\"/></w:rPr><w:t>J2 A</w:t></w:r>")
				+ para("<w:spacing w:before=\"0\" w:after=\"720\"/><w:ind w:left=\"0\"/><w:jc w:val=\"right\"/>", "",
						"<w:r><w:rPr><w:sz w:val=\"40\"/></w:rPr><w:t>J2 B</w:t></w:r>"));
		assertEquals(1, HiddenMarkJoin.process(pkg));
		P joined = paragraph(pkg, 0);
		assertEquals("J2 AJ2 B", textOf(joined));
		assertEquals(BigInteger.valueOf(480), joined.getPPr().getSpacing().getBefore());
		assertEquals(BigInteger.valueOf(720), joined.getPPr().getSpacing().getAfter());
		assertEquals(BigInteger.valueOf(1440), joined.getPPr().getInd().getLeft());
		assertEquals("center", joined.getPPr().getJc().getVal().value());
		R b = (R) joined.getContent().get(1);
		assertEquals(BigInteger.valueOf(40), b.getRPr().getSz().getVal());
		assertEquals(joined, b.getParent());
	}

	/**
	 * J4, S1: a run moved into a paragraph of another style keeps what it had: here out of Normal into a style which
	 * hides, is bold, red and 14pt, so it is given w:vanish, w:b and w:color off and Normal's size, as direct
	 * formatting; its own w:rPr stays.
	 */
	@Test
	public void aMovedRunKeepsItsFormatting() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		style(pkg, "<w:style w:type=\"paragraph\" w:customStyle=\"1\" w:styleId=\"ProbeRunIn\"><w:name w:val=\"ProbeRunIn\"/>"
				+ "<w:basedOn w:val=\"Normal\"/><w:rPr><w:b/><w:color w:val=\"FF0000\"/><w:sz w:val=\"28\"/>" + HIDE + "</w:rPr></w:style>");
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + W + "><w:body>"
				+ para("<w:pStyle w:val=\"ProbeRunIn\"/>", "", "<w:r><w:rPr><w:vanish w:val=\"0\"/></w:rPr><w:t>Heading.</w:t></w:r>")
				+ "<w:p><w:r><w:rPr><w:i/></w:rPr><w:t>body text</w:t></w:r></w:p></w:body></w:document>"));
		RPr normal = pkg.getMainDocumentPart().getPropertyResolver().getEffectiveRPr(null, paragraph(pkg, 1).getPPr());

		assertEquals(1, HiddenMarkJoin.process(pkg));
		P joined = paragraph(pkg, 0);
		RPr moved = ((R) joined.getContent().get(1)).getRPr();
		assertFalse(moved.getVanish().isVal());
		assertFalse(moved.getB().isVal());
		assertEquals("auto", moved.getColor().getVal());
		assertEquals(normal.getSz().getVal(), moved.getSz().getVal());
		assertTrue("its own italic", moved.getI().isVal());
		RPr effective = pkg.getMainDocumentPart().getPropertyResolver().getEffectiveRPr(moved, joined.getPPr());
		assertFalse(HiddenText.isHidden(effective));
		// the heading's own run is untouched
		assertNull(((R) joined.getContent().get(0)).getRPr().getB());
	}

	/** A run moved between two paragraphs of one style is left as it is. */
	@Test
	public void sameStyleMovesUnchanged() throws Exception {
		WordprocessingMLPackage pkg = pkg(markHidden("A") + p("B"));
		HiddenMarkJoin.process(pkg);
		assertNull(((R) paragraph(pkg, 0).getContent().get(1)).getRPr());
	}

	/** J5: a mark hidden by a character style on it joins too. */
	@Test
	public void aMarkHiddenByACharacterStyle() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		style(pkg, "<w:style w:type=\"character\" w:customStyle=\"1\" w:styleId=\"ProbeHiddenChar\"><w:name w:val=\"ProbeHiddenChar\"/>"
				+ "<w:rPr>" + HIDE + "</w:rPr></w:style>");
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + W + "><w:body>"
				+ para("", "<w:rStyle w:val=\"ProbeHiddenChar\"/>", run("J5 A")) + p("J5 B") + "</w:body></w:document>"));
		assertEquals(1, HiddenMarkJoin.process(pkg));
		assertEquals("[J5 AJ5 B, |]", body(pkg).toString());
	}

	/** S1, S2, S3: w:specVanish with w:vanish joins as w:vanish does; alone, it doesn't. */
	@Test
	public void specVanish() throws Exception {
		WordprocessingMLPackage pkg = pkg(para("", HIDE + "<w:specVanish/>", run("S1 head.")) + p("S1 body")
				+ para("", "<w:specVanish/>", run("S3 head.")) + p("S3 body"));
		assertEquals(1, HiddenMarkJoin.process(pkg));
		assertEquals("[S1 head.S1 body, |, S3 head., S3 body]", body(pkg).toString());
	}

	/** E1, E4, the story's end, and the wholly hidden paragraph (D3): no join. */
	@Test
	public void whereNothingJoins() throws Exception {
		String table = "<w:tbl><w:tblPr/><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid><w:tr><w:tc>" + p("cell")
				+ "</w:tc></w:tr></w:tbl>";
		WordprocessingMLPackage pkg = pkg(markHidden("E1 A") + table
				+ markHidden("E4 A") + para("<w:pageBreakBefore/>", "", run("E4 B"))
				+ whollyHidden("W A") + p("W B")
				+ markHidden("last"));
		assertEquals(0, HiddenMarkJoin.process(pkg));
		assertEquals("[E1 A, E4 A, E4 B, W A, W B, last]", body(pkg).toString());
		// E1: the paragraph runs on though the table can't take it: no space after
		assertEquals(BigInteger.ZERO, paragraph(pkg, 0).getPPr().getSpacing().getAfter());
		assertFalse(paragraph(pkg, 0).getPPr().getSpacing().isAfterAutospacing());
		// before a page break, and the wholly hidden paragraph: as they were
		assertNull(paragraph(pkg, 2).getPPr().getSpacing());
		assertNull(paragraph(pkg, 4).getPPr().getSpacing());
	}

	/**
	 * hidepara2 E1, hidepara4 U3b: a hidden mark meeting a table or a frame drops the paragraph's space after, its
	 * style's included (Word: 15.9 and 15.6 pt to the next line, where a shown mark gives 25.9 and 25.5); a shown mark
	 * keeps it; and a joined line stopped by a table past a chained hidden mark drops it too.
	 */
	@Test
	public void noSpaceAfterWhereTheJoinIsStopped() throws Exception {
		String table = "<w:tbl><w:tblPr/><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid><w:tr><w:tc>" + p("cell")
				+ "</w:tc></w:tr></w:tbl>";
		String frame = "<w:framePr w:w=\"2880\" w:wrap=\"around\" w:vAnchor=\"text\" w:hAnchor=\"margin\" w:xAlign=\"right\" w:y=\"1\"/>";
		String after = "<w:spacing w:after=\"240\"/>";
		WordprocessingMLPackage pkg = pkg(para(after, HIDE, run("T A")) + table
				+ para(after, "", run("shown")) + table
				+ para(after, HIDE, run("F A")) + para(frame, "", run("F B"))
				+ markHidden("C A") + para(after, HIDE, run("C B")) + table);
		assertEquals(1, HiddenMarkJoin.process(pkg));
		List<Object> content = pkg.getMainDocumentPart().getContent();
		assertEquals(BigInteger.ZERO, ((P) XmlUtils.unwrap(content.get(0))).getPPr().getSpacing().getAfter());
		assertEquals("a shown mark keeps it", BigInteger.valueOf(240), ((P) XmlUtils.unwrap(content.get(2))).getPPr().getSpacing().getAfter());
		assertEquals(BigInteger.ZERO, ((P) XmlUtils.unwrap(content.get(4))).getPPr().getSpacing().getAfter());
		assertNull("the framed paragraph's own", ((P) XmlUtils.unwrap(content.get(5))).getPPr().getSpacing());
		P chained = (P) XmlUtils.unwrap(content.get(6));
		assertEquals("C AC B", textOf(chained));
		assertEquals(BigInteger.ZERO, chained.getPPr().getSpacing().getAfter());
	}

	/**
	 * E5, hidepara4 U2: a section break on the hidden mark goes, the next section taking the properties of the one the
	 * mark ended, whatever its own said (a next page, landscape); a section break on a shown mark stays.
	 */
	@Test
	public void sectionBreaks() throws Exception {
		String portrait = "<w:sectPr><w:type w:val=\"continuous\"/><w:pgSz w:w=\"11907\" w:h=\"16839\"/></w:sectPr>";
		String landscape = "<w:sectPr><w:pgSz w:w=\"16839\" w:h=\"11907\" w:orient=\"landscape\"/></w:sectPr>";
		WordprocessingMLPackage pkg = pkg("<w:p><w:pPr><w:rPr>" + HIDE + "</w:rPr>" + portrait + "</w:pPr>" + run("U2 A") + "</w:p>"
				+ p("U2 B") + "<w:p><w:pPr>" + landscape + "</w:pPr>" + run("U2 C") + "</w:p>" + p("U2 D")
				+ "<w:p><w:pPr>" + landscape + "</w:pPr>" + run("shown") + "</w:p>" + p("after"));
		assertEquals(1, HiddenMarkJoin.process(pkg));
		assertEquals("[U2 AU2 B, |, U2 C, U2 D, shown, after]", body(pkg).toString());
		assertNull("the break went", paragraph(pkg, 0).getPPr().getSectPr());
		org.docx4j.wml.SectPr merged = paragraph(pkg, 2).getPPr().getSectPr();
		assertEquals("the next section takes the first's properties", "continuous", merged.getType().getVal());
		assertEquals(BigInteger.valueOf(11907), merged.getPgSz().getW());
		assertNotNull("a shown mark's break stays", paragraph(pkg, 4).getPPr().getSectPr().getPgSz().getOrient());
	}

	/** A hidden mark's break before the body's last section: the body's w:sectPr takes its properties. */
	@Test
	public void sectionBreakBeforeTheLastSection() throws Exception {
		WordprocessingMLPackage pkg = pkg("<w:p><w:pPr><w:rPr>" + HIDE + "</w:rPr><w:sectPr><w:type w:val=\"continuous\"/></w:sectPr></w:pPr>"
				+ run("A") + "</w:p>" + p("B") + "<w:sectPr><w:pgSz w:w=\"16839\" w:h=\"11907\" w:orient=\"landscape\"/></w:sectPr>");
		assertEquals(1, HiddenMarkJoin.process(pkg));
		org.docx4j.wml.SectPr last = pkg.getMainDocumentPart().getJaxbElement().getBody().getSectPr();
		assertEquals("continuous", last.getType().getVal());
		assertNull(last.getPgSz());
	}

	/** E6, hidepara4 U1: out of a block-level content control, into one, and from one to the next. */
	@Test
	public void contentControls() throws Exception {
		String out = "<w:sdt><w:sdtPr/><w:sdtContent>" + markHidden("E6 A") + "</w:sdtContent></w:sdt>" + p("E6 B");
		String into = markHidden("IN A") + "<w:sdt><w:sdtPr/><w:sdtContent>" + p("IN B1") + p("IN B2") + "</w:sdtContent></w:sdt>";
		String across = "<w:sdt><w:sdtPr/><w:sdtContent>" + markHidden("X A") + "</w:sdtContent></w:sdt>"
				+ "<w:sdt><w:sdtPr/><w:sdtContent>" + p("X B") + "</w:sdtContent></w:sdt>";
		WordprocessingMLPackage pkg = pkg(out + into + across);
		assertEquals(3, HiddenMarkJoin.process(pkg));
		List<Object> content = pkg.getMainDocumentPart().getContent();
		assertEquals("[E6 AE6 B]", paragraphs(sdtContent(content.get(0))).toString());
		assertEquals("[|, IN AIN B1]", body(pkg).toString());
		assertEquals("[|, IN B2]", paragraphs(sdtContent(content.get(3))).toString());
		assertEquals("[X AX B]", paragraphs(sdtContent(content.get(4))).toString());
		assertEquals("[|]", paragraphs(sdtContent(content.get(5))).toString());
	}

	private static List<Object> sdtContent(Object o) {
		return ((org.docx4j.wml.SdtBlock) XmlUtils.unwrap(o)).getSdtContent().getContent();
	}

	/** hidepara4 U3: a frame and a paragraph outside it don't join, either way about; two framed alike do. */
	@Test
	public void frames() throws Exception {
		String frame = "<w:framePr w:w=\"2880\" w:wrap=\"around\" w:vAnchor=\"text\" w:hAnchor=\"margin\" w:xAlign=\"right\" w:y=\"1\"/>";
		String other = "<w:framePr w:w=\"1440\" w:wrap=\"around\" w:vAnchor=\"text\" w:hAnchor=\"margin\" w:xAlign=\"left\" w:y=\"1\"/>";
		WordprocessingMLPackage pkg = pkg(para(frame, HIDE, run("F1 A")) + p("F1 B")
				+ markHidden("F2 A") + para(frame, "", run("F2 B"))
				+ para(frame, HIDE, run("F3 A")) + para(other, "", run("F3 B"))
				+ para(frame, HIDE, run("F4 A")) + para(frame, "", run("F4 B")));
		assertEquals(1, HiddenMarkJoin.process(pkg));
		assertEquals("[F1 A, F1 B, F2 A, F2 B, F3 A, F3 B, F4 AF4 B, |]", body(pkg).toString());
	}

	/**
	 * In a table cell: joined there too, and where the second paragraph is the cell's last it goes altogether, since
	 * a cell's wholly hidden last paragraph keeps its line (hidepara1 T2).
	 */
	@Test
	public void inACell() throws Exception {
		WordprocessingMLPackage pkg = pkg("<w:tbl><w:tblPr/><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid><w:tr><w:tc>"
				+ markHidden("C A") + p("C B") + "</w:tc><w:tc>" + markHidden("D A") + p("D B") + p("D C") + "</w:tc></w:tr></w:tbl>");
		assertEquals(2, HiddenMarkJoin.process(pkg));
		Tr tr = (Tr) ((Tbl) XmlUtils.unwrap(pkg.getMainDocumentPart().getContent().get(0))).getContent().get(0);
		assertEquals("[C AC B]", paragraphs(((Tc) XmlUtils.unwrap(tr.getContent().get(0))).getContent()).toString());
		assertEquals("[D AD B, |, D C]", paragraphs(((Tc) XmlUtils.unwrap(tr.getContent().get(1))).getContent()).toString());
	}

	/**
	 * CR-089 round 4, class Z: a table's context is made once for the table, not once per cell. A mark hidden by a
	 * character style is resolved in its cell's context; one context per cell, each a walk of the whole table, made the
	 * step quadratic in a table's cells (a corpus document's 33,048 cells took the conversion past 300 s). Here 4,000
	 * cells took 19 s that way, in the test JVM's settings, and take under 0.1 s.
	 */
	@Test
	public void aLargeTableIsWalkedOnce() throws Exception {
		int rows = 100, cols = 40;
		StringBuilder sb = new StringBuilder("<w:tbl><w:tblPr/><w:tblGrid>");
		for (int c = 0; c < cols; c++) sb.append("<w:gridCol w:w=\"500\"/>");
		sb.append("</w:tblGrid>");
		for (int r = 0; r < rows; r++) {
			sb.append("<w:tr>");
			for (int c = 0; c < cols; c++) {
				sb.append("<w:tc>").append(para("", "<w:rStyle w:val=\"ProbeHiddenChar\"/>", run("A"))).append(p("B")).append("</w:tc>");
			}
			sb.append("</w:tr>");
		}
		sb.append("</w:tbl>");
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		style(pkg, "<w:style w:type=\"character\" w:customStyle=\"1\" w:styleId=\"ProbeHiddenChar\"><w:name w:val=\"ProbeHiddenChar\"/>"
				+ "<w:rPr>" + HIDE + "</w:rPr></w:style>");
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + sb + p("after") + "</w:body></w:document>"));
		long t0 = System.nanoTime();
		assertEquals(rows * cols, HiddenMarkJoin.process(pkg));
		long ms = (System.nanoTime() - t0) / 1000000;
		assertTrue("the join took " + ms + " ms over " + rows * cols + " cells", ms < 4000);
		Tr last = (Tr) ((Tbl) XmlUtils.unwrap(pkg.getMainDocumentPart().getContent().get(0))).getContent().get(rows - 1);
		assertEquals("[AB]", paragraphs(((Tc) XmlUtils.unwrap(last.getContent().get(cols - 1))).getContent()).toString());
	}

	/**
	 * hidepara4 U4: a numbered second paragraph which ends its cell still uses up its number ("4." after the table):
	 * it stays, hidden, with an empty content control after it, so that it isn't the cell's last.
	 */
	@Test
	public void aNumberedParagraphEndingItsCell() throws Exception {
		String numbered = "<w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr>";
		WordprocessingMLPackage pkg = pkg("<w:tbl><w:tblPr/><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid><w:tr><w:tc>"
				+ para(numbered, "", run("a")) + para(numbered, HIDE, run("b")) + para(numbered, "", run("c"))
				+ "</w:tc></w:tr></w:tbl>");
		assertEquals(1, HiddenMarkJoin.process(pkg));
		Tr tr = (Tr) ((Tbl) XmlUtils.unwrap(pkg.getMainDocumentPart().getContent().get(0))).getContent().get(0);
		List<Object> cell = ((Tc) XmlUtils.unwrap(tr.getContent().get(0))).getContent();
		assertEquals("[a, bc, |]", paragraphs(cell).toString());
		assertEquals(4, cell.size());
		assertTrue(XmlUtils.unwrap(cell.get(3)) instanceof org.docx4j.wml.SdtBlock);
		assertTrue(((org.docx4j.wml.SdtBlock) XmlUtils.unwrap(cell.get(3))).getSdtContent().getContent().isEmpty());
	}

	/**
	 * hidepara4 U7a: where nothing names a font, Word sets Times New Roman; a run of such a paragraph moved into one
	 * whose style names Courier New keeps Times New Roman.
	 */
	@Test
	public void aMovedRunWithNoFontNamed() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		org.docx4j.wml.Styles styles = pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement();
		styles.getDocDefaults().getRPrDefault().getRPr().setRFonts(null);
		for (Style s : styles.getStyle()) {
			if (s.getRPr() != null) s.getRPr().setRFonts(null);
		}
		style(pkg, "<w:style w:type=\"paragraph\" w:customStyle=\"1\" w:styleId=\"ProbeCourier\"><w:name w:val=\"ProbeCourier\"/>"
				+ "<w:basedOn w:val=\"Normal\"/><w:rPr><w:rFonts w:ascii=\"Courier New\" w:hAnsi=\"Courier New\"/></w:rPr></w:style>");
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + W + "><w:body>"
				+ para("<w:pStyle w:val=\"ProbeCourier\"/>", HIDE, run("Heading.")) + p("body text") + "</w:body></w:document>"));
		assertEquals(1, HiddenMarkJoin.process(pkg));
		org.docx4j.wml.RFonts fonts = ((R) paragraph(pkg, 0).getContent().get(1)).getRPr().getRFonts();
		assertEquals("Times New Roman", fonts.getAscii());
		assertEquals("Times New Roman", fonts.getHAnsi());
	}

	/** j04: a header's and a footnote's paragraphs join; a text box's do. */
	@Test
	public void otherStories() throws Exception {
		WordprocessingMLPackage pkg = pkg(p("body") + "<w:p><w:r><w:pict><v:shape xmlns:v=\"urn:schemas-microsoft-com:vml\"><v:textbox>"
				+ "<w:txbxContent>" + markHidden("T a") + p("T b") + "</w:txbxContent></v:textbox></v:shape></w:pict></w:r></w:p>");
		HeaderPart hp = new HeaderPart();
		hp.setJaxbElement((Hdr) XmlUtils.unmarshalString("<w:hdr " + W + ">" + markHidden("H a") + p("H b") + "</w:hdr>"));
		Relationship rel = pkg.getMainDocumentPart().addTargetPart(hp);
		CTRel ref = new ObjectFactory().createHeaderReference();
		ref.setId(rel.getId());
		((HeaderReference) ref).setType(HdrFtrRef.DEFAULT);
		org.docx4j.wml.SectPr sectPr = new org.docx4j.wml.SectPr();
		sectPr.getEGHdrFtrReferences().add(ref);
		pkg.getMainDocumentPart().getJaxbElement().getBody().setSectPr(sectPr);
		FootnotesPart fp = new FootnotesPart();
		fp.setJaxbElement((CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnotes " + W + ">"
				+ "<w:footnote w:id=\"1\">" + markHidden("F a") + p("F b") + "</w:footnote></w:footnotes>")));
		pkg.getMainDocumentPart().addTargetPart(fp);

		assertEquals(3, HiddenMarkJoin.process(pkg));
		assertEquals("[H aH b, |]", paragraphs(hp.getJaxbElement().getContent()).toString());
		assertEquals("[F aF b, |]", paragraphs(fp.getJaxbElement().getFootnote().get(0).getContent()).toString());
		assertTrue(textOf(paragraph(pkg, 1)), textOf(paragraph(pkg, 1)).equals("T aT b"));
	}

	/** With printHiddenText the mark is drawn, so nothing is joined. */
	@Test
	public void printHiddenText() throws Exception {
		Docx4jProperties.setProperty(HiddenText.PROPERTY_NAME, true);
		WordprocessingMLPackage pkg = pkg(markHidden("A") + p("B"));
		assertEquals(0, HiddenMarkJoin.process(pkg));
		assertEquals("[A, B]", body(pkg).toString());
	}

	/** The join is the export's: the caller's package keeps its paragraphs. */
	@Test
	public void theCallersPackageIsUnchanged() throws Exception {
		WordprocessingMLPackage pkg = pkg(markHidden("A") + p("B") + p("C"));
		String before = pkg.getMainDocumentPart().getXML();
		HTMLSettings settings = Docx4J.createHTMLSettings();
		settings.setOpcPackage(pkg);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toHTML(settings, out, Docx4J.FLAG_EXPORT_PREFER_XSL);
		assertTrue(out.toString("UTF-8"), out.toString("UTF-8").replaceAll("<[^>]*>", "").contains("AB"));
		assertEquals(before, pkg.getMainDocumentPart().getXML());
	}
}
