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
package org.docx4j.jaxb;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.docx4j.XmlUtils;
import org.docx4j.mce.AlternateContent;
import org.docx4j.model.text.TextOptions;
import org.docx4j.model.text.Texts;
import org.docx4j.openpackaging.contenttype.ContentTypes;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.JaxbXmlPartXPathAware;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.Color;
import org.docx4j.wml.Hdr;
import org.docx4j.wml.Numbering;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.RFonts;
import org.docx4j.wml.RPr;
import org.docx4j.wml.Style;
import org.docx4j.wml.Styles;
import org.junit.Test;

/**
 * mc:AlternateContent in run properties (CR-091), read as Word reads it: the first Choice it understands, else the
 * Fallback (WD REQ-302), in any run properties, for any property, the later in document order winning where a
 * property is also given plainly. Each case is one of the Word bridge's sets symex1 to symex4 (28 November 2026),
 * with Word's answer. w14 is understood; w99 ({@link McProbeDocx}) is not.
 */
public class McRunPropertiesTest {

	private static final String RED = "<w:color w:val=\"FF0000\"/><w:sz w:val=\"40\"/>";
	private static final String BLUE = "<w:color w:val=\"0000FF\"/><w:sz w:val=\"20\"/>";
	private static final String W16SE = " xmlns:w16se=\"http://schemas.microsoft.com/office/word/2015/wordml/symex\"";

	private static String ac(String requires, String choice, String fallback) {
		return "<mc:AlternateContent><mc:Choice Requires=\"" + requires + "\">" + choice + "</mc:Choice><mc:Fallback>" + fallback
				+ "</mc:Fallback></mc:AlternateContent>";
	}

	private static String fonts(String face) {
		return "<w:rFonts w:ascii=\"" + face + "\" w:hAnsi=\"" + face + "\" w:cs=\"" + face + "\" w:eastAsia=\"" + face + "\"/>";
	}

	private static String run(String rPr, String text) {
		return "<w:r><w:rPr>" + rPr + "</w:rPr><w:t>" + text + "</w:t></w:r>";
	}

	private static P p(WordprocessingMLPackage pkg, int i) {
		return (P) pkg.getMainDocumentPart().getContent().get(i);
	}

	private static R r(WordprocessingMLPackage pkg, int i) {
		return (R) XmlUtils.unwrap(p(pkg, i).getContent().get(0));
	}

	private static String xml(Object o) {
		return XmlUtils.marshaltoString(o, true, false);
	}

	/** Whether the part was read through the preprocessor and a binder; the part is read first (its unmarshal is lazy). */
	private static boolean hasBinder(JaxbXmlPartXPathAware<?> part) throws Exception {
		part.getJaxbElement();
		Field f = JaxbXmlPartXPathAware.class.getDeclaredField("binder");
		f.setAccessible(true);
		return f.get(part) != null;
	}

	/** symex2 p04 and p01: a run's and a paragraph mark's, any property; on the fast path, the list left empty. */
	@Test
	public void runAndMarkTakeTheBranchWordReads() throws Exception {
		String boldRed = "<w:b/><w:color w:val=\"FF0000\"/>", italicBlue = "<w:i/><w:color w:val=\"0000FF\"/>";
		WordprocessingMLPackage pkg = McProbeDocx.body(
				"<w:p>" + run(ac("w14", boldRed, italicBlue), "R1") + "</w:p>"
				+ "<w:p>" + run(ac("w99", boldRed, italicBlue), "R2") + "</w:p>"
				+ "<w:p><w:pPr><w:rPr>" + ac("w14", RED, BLUE) + "</w:rPr></w:pPr><w:r><w:t>M1</w:t></w:r></w:p>"
				+ "<w:p><w:pPr><w:rPr>" + ac("w99", RED, BLUE) + "</w:rPr></w:pPr><w:r><w:t>M2</w:t></w:r></w:p>"
				+ "<w:p><w:pPr><w:rPr>" + ac("w14", "<w:sz w:val=\"144\"/>", "<w:sz w:val=\"24\"/>") + "</w:rPr></w:pPr></w:p>").load();
		assertFalse("read on the fast path, not the preprocessor's", hasBinder(pkg.getMainDocumentPart()));

		RPr r1 = r(pkg, 0).getRPr(), r2 = r(pkg, 1).getRPr();
		assertTrue(r1.getB() != null && r1.getI() == null && "FF0000".equals(r1.getColor().getVal()));
		assertTrue(r2.getI() != null && r2.getB() == null && "0000FF".equals(r2.getColor().getVal()));
		assertTrue(r1.getAlternateContent() == null && r2.getAlternateContent() == null);

		assertEquals("FF0000", p(pkg, 2).getPPr().getRPr().getColor().getVal());
		assertEquals(40, p(pkg, 2).getPPr().getRPr().getSz().getVal().intValue());
		assertEquals("0000FF", p(pkg, 3).getPPr().getRPr().getColor().getVal());
		assertEquals(144, p(pkg, 4).getPPr().getRPr().getSz().getVal().intValue());
		assertNull(p(pkg, 2).getPPr().getRPr().getAlternateContent());
	}

	/** symex2 p02 and p03: a style's, and the defaults', the defaults' plain properties kept beside the branch's. */
	@Test
	public void stylesAndDefaults() throws Exception {
		String styles = "<w:docDefaults><w:rPrDefault><w:rPr>" + fonts("Aptos")
				+ ac("w14", "<w:color w:val=\"00A000\"/>", "<w:color w:val=\"A000A0\"/>") + "<w:sz w:val=\"22\"/></w:rPr></w:rPrDefault></w:docDefaults>"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"ProbeW14\"><w:name w:val=\"ProbeW14\"/><w:rPr>" + ac("w14", RED, BLUE) + "</w:rPr></w:style>"
				+ "<w:style w:type=\"character\" w:styleId=\"ProbeW99\"><w:name w:val=\"ProbeW99\"/><w:rPr>" + ac("w99", RED, BLUE) + "</w:rPr></w:style>";
		WordprocessingMLPackage pkg = McProbeDocx.body("<w:p><w:r><w:t>D1</w:t></w:r></w:p>")
				.part("styles.xml", ContentTypes.WORDPROCESSINGML_STYLES, Namespaces.STYLES, "rIdS", "w:styles", styles).load();
		Styles s = pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement();
		assertFalse(hasBinder(pkg.getMainDocumentPart().getStyleDefinitionsPart()));
		RPr defaults = s.getDocDefaults().getRPrDefault().getRPr();
		assertEquals("00A000", defaults.getColor().getVal());
		assertEquals("Aptos", defaults.getRFonts().getAscii());
		assertEquals(22, defaults.getSz().getVal().intValue());
		for (Style style : s.getStyle()) {
			if ("ProbeW14".equals(style.getStyleId())) assertEquals("FF0000", style.getRPr().getColor().getVal());
			if ("ProbeW99".equals(style.getStyleId())) assertEquals("0000FF", style.getRPr().getColor().getVal());
		}
	}

	/** symex3: a tracked change's original, on a run (CTRPrChange.RPr) and a mark (CTParaRPrOriginal), replaced in place. */
	@Test
	public void trackedOriginals() throws Exception {
		String change = "<w:rPrChange w:id=\"1\" w:author=\"probe\" w:date=\"2026-11-28T00:00:00Z\"><w:rPr>%s</w:rPr></w:rPrChange>";
		WordprocessingMLPackage pkg = McProbeDocx.body(
				"<w:p>" + run("<w:b/>" + String.format(change, ac("w14", RED, BLUE)), "R1") + "</w:p>"
				+ "<w:p><w:pPr><w:rPr><w:b/>" + String.format(change, ac("w99", RED, BLUE)) + "</w:rPr></w:pPr><w:r><w:t>M2</w:t></w:r></w:p>").load();
		assertFalse(hasBinder(pkg.getMainDocumentPart()));
		String run = xml(p(pkg, 0)), mark = xml(p(pkg, 1));
		assertFalse(run, run.contains("AlternateContent") || mark.contains("AlternateContent"));
		assertTrue(run, run.contains("<w:rPrChange") && run.contains("<w:color w:val=\"FF0000\"/>") && run.contains("<w:sz w:val=\"40\"/>"));
		assertTrue(mark, mark.contains("<w:rPrChange") && mark.contains("<w:color w:val=\"0000FF\"/>") && mark.contains("<w:sz w:val=\"20\"/>"));
	}

	/** symex4: a property both plain and in the element, the later in document order winning; Word's answer for each row. */
	@Test
	public void laterInDocumentOrderWins() throws Exception {
		String f14 = ac("w14", fonts("Times New Roman"), fonts("Arial")), f99 = ac("w99", fonts("Times New Roman"), fonts("Arial"));
		String c14 = ac("w14", "<w:color w:val=\"FF0000\"/>", "<w:color w:val=\"0000FF\"/>"), c99 = ac("w99", "<w:color w:val=\"FF0000\"/>", "<w:color w:val=\"0000FF\"/>");
		String courier = fonts("Courier New"), green = "<w:color w:val=\"00A000\"/>";
		String[][] rows = {
				{ f14, "Times New Roman" }, { courier + f14, "Times New Roman" }, { f14 + courier, "Courier New" },
				{ courier + f99, "Arial" }, { f99 + courier, "Courier New" },
				{ c14, "FF0000" }, { green + c14, "FF0000" }, { c14 + green, "00A000" }, { green + c99, "0000FF" }, { c99 + green, "00A000" } };
		StringBuilder body = new StringBuilder();
		for (String[] row : rows) body.append("<w:p>").append(run(row[0], "x")).append("</w:p>");
		WordprocessingMLPackage pkg = McProbeDocx.body(body.toString()).load();
		for (int i = 0; i < rows.length; i++) {
			RPr rPr = r(pkg, i).getRPr();
			String got = i < 5 ? rPr.getRFonts().getAscii() : rPr.getColor().getVal();
			assertEquals("row " + i, rows[i][1], got);
		}
	}

	/** symex1: Word's own emoji run, its rPr's pair resolved and its content's element kept whole. */
	@Test
	public void wordsEmojiRun() throws Exception {
		String emoji = fonts("Segoe UI Emoji");
		WordprocessingMLPackage pkg = McProbeDocx.body("<w:p" + W16SE + "><w:r><w:rPr><mc:AlternateContent><mc:Choice Requires=\"w16se\">" + emoji
				+ "</mc:Choice><mc:Fallback>" + emoji + "</mc:Fallback></mc:AlternateContent></w:rPr><mc:AlternateContent><mc:Choice Requires=\"w16se\">"
				+ "<w16se:symEx w16se:font=\"Segoe UI Emoji\" w16se:char=\"1F600\"/></mc:Choice><mc:Fallback><w:t>😀</w:t></mc:Fallback>"
				+ "</mc:AlternateContent></w:r></w:p>").load();
		assertFalse(hasBinder(pkg.getMainDocumentPart()));
		R r = r(pkg, 0);
		assertEquals("Segoe UI Emoji", r.getRPr().getRFonts().getAscii());
		assertNull(r.getRPr().getAlternateContent());
		boolean kept = false;
		for (Object o : r.getContent()) kept |= XmlUtils.unwrap(o) instanceof AlternateContent;
		assertTrue("the run's own element is kept whole", kept);
		assertEquals("😀", Texts.plainText(pkg, new TextOptions()).trim());
	}

	/** Either load mode, and a part the preprocessor reads (another element StAX rejects): the same branch. */
	@Test
	public void preserveModeAndThePreprocessorsPath() throws Exception {
		String r1 = "<w:p>" + run(ac("w14", "<w:b/><w:color w:val=\"FF0000\"/>", "<w:i/><w:color w:val=\"0000FF\"/>"), "R1") + "</w:p>";
		WordprocessingMLPackage pkg = McProbeDocx.body(r1).load(McLoadMode.PRESERVE);
		assertEquals("FF0000", r(pkg, 0).getRPr().getColor().getVal());
		pkg = McProbeDocx.body(r1 + "<w:p><w:pPr><w14:nonsense/></w:pPr><w:r><w:t>rejected</w:t></w:r></w:p>").load();
		assertTrue("the probe took the preprocessor's path", hasBinder(pkg.getMainDocumentPart()));
		RPr rPr = r(pkg, 0).getRPr();
		assertTrue("Word's branch, not the drawing rule's Fallback", rPr.getB() != null && "FF0000".equals(rPr.getColor().getVal()));
		assertNull(rPr.getAlternateContent());
	}

	/** A save writes the branch plainly, as Word's does; one built in memory is written, and resolve() reads it as a reload would. */
	@Test
	public void savedAndBuilt() throws Exception {
		WordprocessingMLPackage pkg = McProbeDocx.body("<w:p>" + run(ac("w14", "<w:color w:val=\"FF0000\"/>", "<w:color w:val=\"0000FF\"/>"), "R1") + "</w:p>").load();
		pkg.getMainDocumentPart().getContent(); // read (a part never read is saved as it came)
		String saved = documentXml(McProbeDocx.save(pkg));
		assertFalse(saved, saved.contains("AlternateContent"));
		assertTrue(saved, saved.contains("w:val=\"FF0000\""));

		RPr built = new RPr();
		built.setRFonts(rFonts("Courier New"));
		built.setAlternateContent(fontsElement("w14", "Times New Roman", "Arial"));
		assertTrue(xml(r(built)).contains("mc:AlternateContent"));
		// written before the plain rFonts, so a reload keeps the plain one, and resolve() agrees
		WordprocessingMLPackage made = WordprocessingMLPackage.createPackage();
		made.getMainDocumentPart().getContent().add(p(r(built)));
		WordprocessingMLPackage reloaded = WordprocessingMLPackage.load(new ByteArrayInputStream(McProbeDocx.save(made)));
		assertEquals("Courier New", r(reloaded, 0).getRPr().getRFonts().getAscii());
		McRunProperties.resolve(built);
		assertEquals("Courier New", built.getRFonts().getAscii());
		assertNull(built.getAlternateContent());

		RPr alone = new RPr();
		alone.setAlternateContent(fontsElement("w14", "Times New Roman", "Arial"));
		McRunProperties.resolve(alone);
		assertEquals("Times New Roman", alone.getRFonts().getAscii());
		RPr unknown = new RPr();
		Color plain = new Color();
		plain.setVal("00A000");
		unknown.setColor(plain);
		unknown.setAlternateContent(fontsElement("w99", "Times New Roman", "Arial"));
		McRunProperties.resolve(unknown);
		assertEquals("Arial", unknown.getRFonts().getAscii());
		assertEquals("00A000", unknown.getColor().getVal());
	}

	/** WD 0.105's NOTE under REQ-302: a w:vanish under the element hides the run where the branch Word reads gives it. */
	@Test
	public void vanishFromTheBranchWordReads() throws Exception {
		WordprocessingMLPackage pkg = McProbeDocx.body("<w:p>" + run(ac("w14", "<w:vanish/>", ""), "HIDDEN") + "<w:r><w:t>shown</w:t></w:r></w:p>"
				+ "<w:p>" + run(ac("w99", "<w:vanish/>", ""), "VISIBLE") + "</w:p>").load();
		assertEquals("shown\nVISIBLE", Texts.plainText(pkg, new TextOptions()).trim());
	}

	/** XmlUtils' unmarshal of a fragment resolves it as a part's load does (the review's finding 1). */
	@Test
	public void xmlUtilsUnmarshalResolvesIt() throws Exception {
		String emoji = fonts("Segoe UI Emoji");
		P p = (P) XmlUtils.unmarshalString("<w:p xmlns:w=\"" + McProbeDocx.W + "\" xmlns:mc=\"" + McProbeDocx.MC + "\"" + W16SE + "><w:r><w:rPr>"
				+ "<mc:AlternateContent><mc:Choice Requires=\"w16se\">" + emoji + "</mc:Choice><mc:Fallback>" + emoji + "</mc:Fallback></mc:AlternateContent>"
				+ "</w:rPr><w:t>x</w:t></w:r></w:p>");
		RPr rPr = ((R) XmlUtils.unwrap(p.getContent().get(0))).getRPr();
		assertEquals("Segoe UI Emoji", rPr.getRFonts().getAscii());
		assertNull(rPr.getAlternateContent());
	}

	/** An element nested in a branch is resolved too, and a property a branch repeats is merged as a repeated one is (findings 4, 5). */
	@Test
	public void nestedAndRepeatedInABranch() throws Exception {
		WordprocessingMLPackage pkg = McProbeDocx.body(
				"<w:p>" + run(ac("w14", ac("w14", "<w:b/>", "<w:i/>"), ""), "N1") + "</w:p>"
				+ "<w:p>" + run(ac("w14", "<w:rFonts w:ascii=\"A\"/><w:rFonts w:cs=\"C\"/>", ""), "N2") + "</w:p>").load();
		RPr nested = r(pkg, 0).getRPr();
		assertTrue(nested.getB() != null && nested.getI() == null);
		RFonts merged = r(pkg, 1).getRPr().getRFonts();
		assertEquals("A", merged.getAscii());
		assertEquals("C", merged.getCs());
	}

	private static final String TWO_FONTS = "<w:rFonts w:ascii=\"Courier New\" w:hAnsi=\"Courier New\"/><w:rFonts w:eastAsia=\"MS Mincho\"/>";
	private static final String TWO_COLOURS = "<w:color w:val=\"FF0000\"/><w:color w:val=\"00B050\"/>";

	private static void assertMerged(String where, RFonts f) {
		assertEquals(where, "Courier New", f.getAscii());
		assertEquals(where, "Courier New", f.getHAnsi());
		assertEquals(where, "MS Mincho", f.getEastAsia());
	}

	/**
	 * A property the branch gives twice, in parts other than the main document part: Word's reading in every part, the
	 * later colour, the two w:rFonts merged. check 86's P5 (core-ts, a character style) and round reparts-w1's S2, S4,
	 * D2, H2 and L2 (a character and a paragraph style, the defaults, a header, a numbering level), Word
	 * 16.0.20326.20440, 20 December 2026, from Word's saves and PDFs. A branch's w:rFonts merged over a plain one read
	 * before it, in a style: Word's rule in the main document part (symex4) and, for a repeat, in every part.
	 */
	@Test
	public void branchRepeatsInEveryPart() throws Exception {
		String styles = "<w:docDefaults><w:rPrDefault><w:rPr>" + ac("w14", TWO_FONTS + TWO_COLOURS, "<w:color w:val=\"0070C0\"/>")
				+ "<w:sz w:val=\"22\"/></w:rPr></w:rPrDefault></w:docDefaults>"
				+ "<w:style w:type=\"character\" w:styleId=\"CharBranch\"><w:name w:val=\"CharBranch\"/><w:rPr>"
				+ ac("w14", TWO_FONTS + TWO_COLOURS, "<w:color w:val=\"0070C0\"/>") + "</w:rPr></w:style>"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"ParaBranch\"><w:name w:val=\"ParaBranch\"/><w:rPr>"
				+ ac("w14", TWO_FONTS + TWO_COLOURS, "<w:color w:val=\"0070C0\"/>") + "</w:rPr></w:style>"
				+ "<w:style w:type=\"character\" w:styleId=\"PlainThenBranch\"><w:name w:val=\"PlainThenBranch\"/><w:rPr>"
				+ "<w:rFonts w:ascii=\"Courier New\" w:hAnsi=\"Courier New\"/>" + ac("w14", "<w:rFonts w:eastAsia=\"MS Mincho\"/>", "") + "</w:rPr></w:style>";
		String header = "<w:p>" + run(ac("w14", TWO_FONTS + TWO_COLOURS, "<w:color w:val=\"0070C0\"/>"), "H2") + "</w:p>";
		String numbering = "<w:abstractNum w:abstractNumId=\"1\"><w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/>"
				+ "<w:lvlText w:val=\"%1.\"/><w:rPr>" + ac("w14", TWO_FONTS + TWO_COLOURS, "<w:color w:val=\"0070C0\"/>") + "</w:rPr></w:lvl></w:abstractNum>"
				+ "<w:num w:numId=\"2\"><w:abstractNumId w:val=\"1\"/></w:num>";
		WordprocessingMLPackage pkg = McProbeDocx.body("<w:p><w:r><w:t>body</w:t></w:r></w:p>")
				.part("styles.xml", ContentTypes.WORDPROCESSINGML_STYLES, Namespaces.STYLES, "rIdS", "w:styles", styles)
				.part("header1.xml", ContentTypes.WORDPROCESSINGML_HEADER, Namespaces.HEADER, "rIdH", "w:hdr", header)
				.part("numbering.xml", ContentTypes.WORDPROCESSINGML_NUMBERING, Namespaces.NUMBERING, "rIdN", "w:numbering", numbering).load();

		Styles s = pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement();
		RPr defaults = s.getDocDefaults().getRPrDefault().getRPr();
		assertMerged("D2", defaults.getRFonts());
		assertEquals("D2", "00B050", defaults.getColor().getVal());
		for (Style style : s.getStyle()) {
			if (style.getStyleId().matches("(Char|Para)Branch")) {
				assertMerged(style.getStyleId(), style.getRPr().getRFonts());
				assertEquals(style.getStyleId(), "00B050", style.getRPr().getColor().getVal());
			}
			if ("PlainThenBranch".equals(style.getStyleId())) assertMerged("PlainThenBranch", style.getRPr().getRFonts());
		}

		Hdr hdr = ((HeaderPart) pkg.getMainDocumentPart().getRelationshipsPart().getPart("rIdH")).getJaxbElement();
		RPr h2 = ((R) XmlUtils.unwrap(((P) hdr.getContent().get(0)).getContent().get(0))).getRPr();
		assertMerged("H2", h2.getRFonts());
		assertEquals("H2", "00B050", h2.getColor().getVal());

		Numbering n = ((NumberingDefinitionsPart) pkg.getMainDocumentPart().getRelationshipsPart().getPart("rIdN")).getJaxbElement();
		RPr l2 = n.getAbstractNum().get(0).getLvl().get(0).getRPr();
		assertMerged("L2", l2.getRFonts());
		assertEquals("L2", "00B050", l2.getColor().getVal());
	}

	/**
	 * A property the branch gives twice in a tracked change's original, a list form: once, as Word's save writes it, the
	 * later colour and the two w:rFonts merged. check 86's P6 (core-ts) and round reparts-w1's T2 and T4 (a run's
	 * original and a mark's), Word 16.0.20326.20440, 20 December 2026, from Word's saves.
	 */
	@Test
	public void branchRepeatsInTrackedOriginals() throws Exception {
		String change = "<w:rPrChange w:id=\"%d\" w:author=\"Probe\" w:date=\"2026-12-20T00:00:00Z\"><w:rPr>%s</w:rPr></w:rPrChange>";
		WordprocessingMLPackage pkg = McProbeDocx.body(
				"<w:p>" + run("<w:i/>" + String.format(change, 1, ac("w14", TWO_COLOURS, "<w:color w:val=\"0070C0\"/>")), "P6") + "</w:p>"
				+ "<w:p>" + run("<w:i/>" + String.format(change, 2, ac("w14", TWO_FONTS, "")), "T2") + "</w:p>"
				+ "<w:p><w:pPr><w:rPr><w:i/>" + String.format(change, 3, ac("w14", TWO_FONTS + TWO_COLOURS, "<w:color w:val=\"0070C0\"/>"))
				+ "</w:rPr></w:pPr><w:r><w:t>T4</w:t></w:r></w:p>").load();
		String p6 = xml(p(pkg, 0)), t2 = xml(p(pkg, 1)), t4 = xml(p(pkg, 2));
		String once = "<w:rFonts w:ascii=\"Courier New\" w:hAnsi=\"Courier New\" w:eastAsia=\"MS Mincho\"/>";
		assertEquals(p6, 1, count(p6, "<w:color "));
		assertTrue(p6, p6.contains("<w:color w:val=\"00B050\"/>"));
		assertEquals(t2, 1, count(t2, "<w:rFonts "));
		assertTrue(t2, t2.contains(once));
		assertEquals(t4, 1, count(t4, "<w:rFonts "));
		assertEquals(t4, 1, count(t4, "<w:color "));
		assertTrue(t4, t4.contains(once) && t4.contains("<w:color w:val=\"00B050\"/>"));
		assertFalse(t4, (p6 + t2 + t4).contains("AlternateContent"));
	}

	private static int count(String s, String of) {
		int n = 0;
		for (int at = s.indexOf(of); at >= 0; at = s.indexOf(of, at + 1)) n++;
		return n;
	}

	/**
	 * Two elements in one run properties, each giving the colour: the later wins, each being resolved as it is read,
	 * before it replaces the earlier in the single property (the review's finding 3, which a list allowed in memory).
	 */
	@Test
	public void twoElementsInOneRunProperties() throws Exception {
		String c1 = ac("w14", "<w:color w:val=\"111111\"/>", ""), c2 = ac("w14", "<w:color w:val=\"222222\"/>", "");
		WordprocessingMLPackage pkg = McProbeDocx.body("<w:p>" + run(c1 + c2, "x") + "</w:p>").load();
		RPr rPr = r(pkg, 0).getRPr();
		assertEquals("222222", rPr.getColor().getVal());
		assertNull(rPr.getAlternateContent());
	}

	/**
	 * The portfolio's mcvanish1 round (its text-extraction paper's §7.18 and the WD 0.105 NOTE under REQ-302; built by
	 * docx4j-portfolio's scripts/probes/mcvanish_build.py; Word 16.0.20326.20318, 28 November 2026): w:vanish, w:caps
	 * and w:smallCaps inside the element in a run's, a mark's and styles' run properties. Word's answers, hiding from its
	 * PDF and the properties from its save: hidden V0 V1 V4 V6, shown V2 V3 V5; no line for M0 M1 S3, an empty line for
	 * M2 M3; S1 hidden, S2 shown; capitals C0 C1 C4 S4, as stored C2 C3; small caps K0 K1, K2 as stored; N1 present.
	 */
	@Test
	public void wordsMcvanishRound() throws Exception {
		WordprocessingMLPackage runs = WordprocessingMLPackage.load(org.docx4j.utils.ResourceUtils.getResource("mc-rpr/mv01-runs.docx"));
		assertEquals("mcvanish1 mv01-runs\nV0[]\nV1[]\nV2[vtwofallbackhides]\nV3[vthreezzchoicehides]\nV4[]\nV5[vfiveplainthenunhide]\nV6[]\n"
				+ "C0[CZEROPLAINCAPS]\nC1[CONECHOICECAPS]\nC2[ctwofallbackcaps]\nC3[cthreezzchoicecaps]\nC4[CFOURZZFALLBACKCAPS]\n"
				+ "K0[kzeroplainsmallcaps]\nK1[konechoicesmallcaps]\nK2[ktwofallbacksmallcaps]\nN1[nonechoicewhitetiny]\nEND\n",
				Texts.plainText(runs, new TextOptions()));
		String upper = Texts.plainText(runs, new TextOptions().smallCaps(TextOptions.SmallCaps.UPPER));
		assertTrue(upper, upper.contains("K0[KZEROPLAINSMALLCAPS]\nK1[KONECHOICESMALLCAPS]\nK2[ktwofallbacksmallcaps]\n"));
		WordprocessingMLPackage marks = WordprocessingMLPackage.load(org.docx4j.utils.ResourceUtils.getResource("mc-rpr/mv02-marks-styles.docx"));
		assertEquals("mcvanish1 mv02-marks-styles\nM0-before\nM0-after\nM1-before\nM1-after\nM2-before\n\nM2-after\nM3-before\n\nM3-after\n"
				+ "S1[]\nS2[stwocharstylezz]\nS3-before\nS3-after\nS4[SFOURCHARSTYLECAPS]\nEND\n", Texts.plainText(marks, new TextOptions()));
	}

	private static RFonts rFonts(String face) {
		RFonts f = new RFonts();
		f.setAscii(face);
		f.setHAnsi(face);
		return f;
	}

	private static AlternateContent fontsElement(String requires, String choiceFace, String fallbackFace) {
		AlternateContent ac = new AlternateContent();
		AlternateContent.Choice choice = new AlternateContent.Choice();
		choice.setRequires(requires);
		choice.getAny().add(rFonts(choiceFace));
		ac.getChoice().add(choice);
		AlternateContent.Fallback fallback = new AlternateContent.Fallback();
		fallback.getAny().add(rFonts(fallbackFace));
		ac.setFallback(fallback);
		return ac;
	}

	private static R r(RPr rPr) {
		R r = new R();
		r.setRPr(rPr);
		return r;
	}

	private static P p(R r) {
		P p = new P();
		p.getContent().add(r);
		return p;
	}

	private static String documentXml(byte[] docx) throws Exception {
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(docx))) {
			for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
				if ("word/document.xml".equals(e.getName())) return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
			}
		}
		throw new AssertionError("no word/document.xml");
	}
}
