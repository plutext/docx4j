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
package org.docx4j.openpackaging;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigInteger;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.PPrBase;
import org.docx4j.wml.Styles;
import org.junit.Test;

/**
 * Strict OOXML (ISO 29500 strict, "purl.oclc.org" namespaces) documents as
 * Word saves them: they load, their points become the transitional integers,
 * and they round-trip.
 * <p>
 * Every strict document Word writes carries
 * {@code <w:spacing w:after="8pt" w:line="12.95pt"/>} in its docDefaults; until
 * 2026-09-21 the strict-to-transitional preprocessor
 * (org/docx4j/jaxb/mc-preprocessor.xslt) passed such values through and the
 * styles part failed to unmarshal ({@code NumberFormatException: "12.95pt"}),
 * so no strict document loaded at all.
 */
public class StrictLoadTest {

	static final String[] STRICT = {
			"strict/strict-sample-docx.docx",
			"strict/strict-chart.docx",
			"strict/strict-smartart.docx",
			"strict/strict-math.docx",
			"strict/strict-ole-object.docx" };

	static WordprocessingMLPackage load(String name) throws Exception {
		InputStream is = StrictLoadTest.class.getClassLoader().getResourceAsStream(name);
		assertNotNull(name, is);
		return WordprocessingMLPackage.load(is);
	}

	@Test
	public void strictDocumentsLoadAndRoundTrip() throws Exception {
		for (String name : STRICT) {
			WordprocessingMLPackage pkg;
			try {
				pkg = load(name);
			} catch (Exception e) {
				throw new AssertionError(name + ": " + e, e);
			}
			assertTrue(name, pkg.isWasStrict());
			assertNotNull(name + " styles", pkg.getMainDocumentPart().getStyleDefinitionsPart().getContents());
			assertNotNull(name + " document", pkg.getMainDocumentPart().getContents());

			ByteArrayOutputStream baos = new ByteArrayOutputStream();
			pkg.save(baos);
			WordprocessingMLPackage again = WordprocessingMLPackage.load(new ByteArrayInputStream(baos.toByteArray()));
			assertNotNull(name + " reloaded", again.getMainDocumentPart().getContents());
		}
	}

	/** points to twips: Word's docDefaults after="8pt" line="12.95pt" are 160 and 259 */
	@Test
	public void docDefaultsSpacingInTwips() throws Exception {
		WordprocessingMLPackage pkg = load("strict/strict-smartart.docx");
		Styles styles = pkg.getMainDocumentPart().getStyleDefinitionsPart().getContents();
		PPrBase.Spacing spacing = styles.getDocDefaults().getPPrDefault().getPPr().getSpacing();
		assertEquals(BigInteger.valueOf(160), spacing.getAfter());
		assertEquals(BigInteger.valueOf(259), spacing.getLine());
	}

	/**
	 * Strict keeps the 2010 shape elements in the wordprocessingDrawing namespace
	 * (wp:wsp); transitional wants wps:wsp, wps:spPr, wps:txbx ... A wp:wsp left in
	 * the transitional wp namespace is an unknown element there, and Word refuses
	 * the document.
	 */
	@Test
	public void textBoxesBecomeWordprocessingShape() throws Exception {
		WordprocessingMLPackage pkg = load("strict/strict-smartart.docx");
		String document = pkg.getMainDocumentPart().getXML();
		String wps = "http://schemas.microsoft.com/office/word/2010/wordprocessingShape";
		assertTrue(document, document.contains("wsp") && document.contains(wps));
		// every wsp-family element is in the wps namespace: the marshalled prefix is wps
		for (String local : new String[] { "wsp", "cNvSpPr", "spPr", "txbx", "bodyPr" }) {
			assertTrue(local, document.contains("<wps:" + local));
			assertTrue(local + " must not be left in wp", !document.contains("<wp:" + local));
		}
		assertTrue(document, document.contains("<w:txbxContent"));
	}

	/** no point value survives into the transitional parts (spacing, indents, table widths, tabs, settings) */
	@Test
	public void noPointsSurvive() throws Exception {
		java.util.regex.Pattern pt = java.util.regex.Pattern.compile("=\"[-0-9.]+pt\"");
		for (String name : STRICT) {
			WordprocessingMLPackage pkg = load(name);
			String[] xml = {
					pkg.getMainDocumentPart().getStyleDefinitionsPart().getXML(),
					pkg.getMainDocumentPart().getXML(),
					pkg.getMainDocumentPart().getDocumentSettingsPart().getXML() };
			for (String x : xml) {
				java.util.regex.Matcher m = pt.matcher(x);
				boolean found = m.find();
				assertTrue(name + ": " + (found ? m.group() : ""), !found);
			}
		}
	}

	/**
	 * strict-sample-docx.docx with its document part replaced: a strict body (purl namespaces, as Word writes one)
	 * holding the three shapes below.  Found by neurotic_docx_bench (2 December 2026): a load and save of a strict
	 * document Word wrote gave schema errors in each.
	 */
	static WordprocessingMLPackage strictBody(String body) throws Exception {
		String document = "<w:document xmlns:w=\"http://purl.oclc.org/ooxml/wordprocessingml/main\""
				+ " xmlns:wp=\"http://purl.oclc.org/ooxml/drawingml/wordprocessingDrawing\""
				+ " xmlns:a=\"http://purl.oclc.org/ooxml/drawingml/main\""
				+ " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\""
				+ " xmlns:wp14=\"http://schemas.microsoft.com/office/word/2010/wordprocessingDrawing\""
				+ " mc:Ignorable=\"wp14\" w:conformance=\"strict\"><w:body>" + body + "<w:sectPr/></w:body></w:document>";
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (java.util.zip.ZipInputStream in = new java.util.zip.ZipInputStream(
				StrictLoadTest.class.getClassLoader().getResourceAsStream("strict/strict-sample-docx.docx"));
				java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(out)) {
			for (java.util.zip.ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
				zip.putNextEntry(new java.util.zip.ZipEntry(e.getName()));
				zip.write(e.getName().equals("word/document.xml") ? document.getBytes(java.nio.charset.StandardCharsets.UTF_8) : in.readAllBytes());
				zip.closeEntry();
			}
		}
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(out.toByteArray()));
		assertTrue(pkg.isWasStrict());
		return pkg;
	}

	/**
	 * Strict's tab alignments start and end are transitional's left and right (as Word saves a strict document as
	 * transitional); docx4j's ST_TabJc has neither, so the value was lost and the w:tab saved without its required w:val.
	 */
	@Test
	public void tabAlignmentsStartAndEndAreLeftAndRight() throws Exception {
		WordprocessingMLPackage pkg = strictBody("<w:p><w:pPr><w:tabs><w:tab w:val=\"start\" w:pos=\"72pt\"/>"
				+ "<w:tab w:val=\"center\" w:pos=\"234pt\"/><w:tab w:val=\"end\" w:leader=\"dot\" w:pos=\"468pt\"/></w:tabs></w:pPr>"
				+ "<w:r><w:t>tabs</w:t></w:r></w:p>");
		org.docx4j.wml.P p = (org.docx4j.wml.P) pkg.getMainDocumentPart().getContent().get(0);
		java.util.List<org.docx4j.wml.CTTabStop> tabs = p.getPPr().getTabs().getTab();
		assertEquals(org.docx4j.wml.STTabJc.LEFT, tabs.get(0).getVal());
		assertEquals(org.docx4j.wml.STTabJc.CENTER, tabs.get(1).getVal());
		assertEquals(org.docx4j.wml.STTabJc.RIGHT, tabs.get(2).getVal());
		assertEquals(BigInteger.valueOf(9360), tabs.get(2).getPos());
	}

	/**
	 * An anchored drawing's position in an mc:AlternateContent (Word writes a wp14 percentage in the Choice and the
	 * offset in the Fallback): the Fallback chosen is converted like the rest of the part.  It was copied as it stood,
	 * in strict's namespace, so wp:positionH was lost (and the anchor saved without it, which the schema forbids).
	 */
	@Test
	public void aPositionInAlternateContentIsConverted() throws Exception {
		WordprocessingMLPackage pkg = strictBody("<w:p><w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\""
				+ " simplePos=\"0\" relativeHeight=\"1\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<mc:AlternateContent><mc:Choice Requires=\"wp14\"><wp:positionH relativeFrom=\"page\"><wp14:pctPosHOffset>45.5%</wp14:pctPosHOffset></wp:positionH></mc:Choice>"
				+ "<mc:Fallback><wp:positionH relativeFrom=\"page\"><wp:posOffset>4576445</wp:posOffset></wp:positionH></mc:Fallback></mc:AlternateContent>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>211539</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"914400\" cy=\"914400\"/><wp:wrapNone/><wp:docPr id=\"1\" name=\"Picture 1\"/>"
				+ "<a:graphic><a:graphicData uri=\"http://purl.oclc.org/ooxml/drawingml/picture\"/></a:graphic></wp:anchor></w:drawing></w:r></w:p>");
		org.docx4j.finders.ClassFinder finder = new org.docx4j.finders.ClassFinder(org.docx4j.dml.wordprocessingDrawing.Anchor.class);
		new org.docx4j.TraversalUtil(pkg.getMainDocumentPart().getContent(), finder);
		assertEquals(1, finder.results.size());
		org.docx4j.dml.wordprocessingDrawing.Anchor anchor = (org.docx4j.dml.wordprocessingDrawing.Anchor) finder.results.get(0);
		assertNotNull("positionH", anchor.getPositionH());
		assertEquals(Integer.valueOf(4576445), anchor.getPositionH().getPosOffset());
		assertEquals(Integer.valueOf(211539), anchor.getPositionV().getPosOffset());
	}

	/**
	 * A drawing of strict's own shapes (wp:wsp, Office 2010's wps:wsp in transitional, which ECMA-376 doesn't define)
	 * goes in an mc:AlternateContent whose mc:Choice requires wps, as Word writes it in transitional (less Word's VML
	 * Fallback), and stays so through a save.  It stood bare in the run.
	 */
	@Test
	public void strictShapesGoInAChoiceRequiringThem() throws Exception {
		WordprocessingMLPackage pkg = strictBody("<w:p><w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\""
				+ " simplePos=\"0\" relativeHeight=\"1\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"914400\" cy=\"914400\"/><wp:wrapNone/><wp:docPr id=\"2\" name=\"Shape 2\"/>"
				+ "<a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\">"
				+ "<wp:wsp><wp:cNvSpPr/><wp:spPr/><wp:bodyPr/></wp:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r></w:p>");
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		pkg.save(baos);
		String document = WordprocessingMLPackage.load(new ByteArrayInputStream(baos.toByteArray())).getMainDocumentPart().getXML();
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("<mc:Choice Requires=\"wps\"[^>]*>\\s*<w:drawing>.*?<wps:wsp", java.util.regex.Pattern.DOTALL).matcher(document);
		assertTrue(document, m.find());
		assertTrue(document, document.contains("xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\""));
	}

	/**
	 * An embedded object as Word writes one in strict: an mc:AlternateContent whose Choice is VML and whose Fallback
	 * (the one taken) is a w:object holding a w:drawing and a w:objectEmbed.  The Fallback is converted, so the object
	 * is kept (it was lost), and its w:objectEmbed (kept as DOM, w:object's content being open) keeps its prefix: built
	 * unprefixed, it declared its namespace the default, which diffx's writer couldn't then write past.
	 */
	@Test
	public void anObjectInAlternateContentIsKept() throws Exception {
		WordprocessingMLPackage pkg = strictBody("<w:p><w:r><mc:AlternateContent xmlns:v=\"urn:schemas-microsoft-com:vml\""
				+ " xmlns:r=\"http://purl.oclc.org/ooxml/officeDocument/relationships\"><mc:Choice Requires=\"v\"><w:object><v:shape id=\"_x0000_i1025\"/></w:object></mc:Choice>"
				+ "<mc:Fallback><w:object><w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\"><wp:extent cx=\"4596130\" cy=\"1852930\"/>"
				+ "<wp:docPr id=\"16\" name=\"Object 1\"/><a:graphic><a:graphicData uri=\"http://purl.oclc.org/ooxml/drawingml/picture\"/></a:graphic></wp:inline></w:drawing>"
				+ "<w:objectEmbed w:drawAspect=\"content\" r:id=\"rId19\" w:progId=\"Excel.Sheet.12\" w:shapeId=\"16\" w:fieldCodes=\"\"/></w:object></mc:Fallback>"
				+ "</mc:AlternateContent></w:r></w:p>");
		String document = pkg.getMainDocumentPart().getXML();
		assertTrue(document, document.matches("(?s).*<w:object[ >].*<w:drawing>.*<w:objectEmbed [^>]*w:progId=\"Excel.Sheet.12\".*"));
		assertTrue(document, !document.matches("(?s).*<objectEmbed .*"));
	}

	/**
	 * Strict's table borders start and end are transitional's left and right: the strict sample's Table Grid has all
	 * four sides.  docx4j's CT_TblBorders has neither start nor end, so they were lost and a strict table had no left or
	 * right border.  (Its table cell margins, given as start and end too, docx4j binds as they are.)
	 */
	@Test
	public void tableBordersStartAndEndAreLeftAndRight() throws Exception {
		WordprocessingMLPackage pkg = load("strict/strict-sample-docx.docx");
		org.docx4j.wml.Style grid = null;
		for (org.docx4j.wml.Style s : pkg.getMainDocumentPart().getStyleDefinitionsPart().getContents().getStyle()) {
			if (s.getTblPr() != null && s.getTblPr().getTblBorders() != null && s.getTblPr().getTblBorders().getTop() != null) grid = s;
		}
		assertNotNull("a table style with borders", grid);
		org.docx4j.wml.TblBorders borders = grid.getTblPr().getTblBorders();
		assertNotNull("left", borders.getLeft());
		assertNotNull("right", borders.getRight());
		assertEquals(borders.getTop().getVal(), borders.getLeft().getVal());
		assertEquals(borders.getTop().getSz(), borders.getRight().getSz());
	}


	/**
	 * An mc:AlternateContent in a strict part is kept whole, as one in a transitional part is (the preprocessor's
	 * admitted parents, in strict's namespace too).  strict-ole-object.docx (the strict sample with an embedded
	 * workbook added, as Word writes one in a strict document): a Choice Requires="v", the VML object with its
	 * o:OLEObject, and a Fallback of strict's own form, a w:drawing and a w:objectEmbed.  Until 17.3.8 a strict part's
	 * every mc:AlternateContent was resolved at load by docx4j.jaxb.mc.preferChoice, which doesn't name v, so the
	 * Fallback was taken: written out as transitional, its w:objectEmbed made Word refuse the whole document (bridge
	 * rounds ndb-17-w2, ndb-17-w3: neurotic_docx_bench's strict01); kept whole, Word opens it, the VML read (ndb-17-w4).
	 */
	@Test
	public void anAlternateContentIsKeptWhole() throws Exception {
		WordprocessingMLPackage pkg = load("strict/strict-ole-object.docx");
		String doc = org.docx4j.XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, true);
		assertTrue(doc, doc.matches("(?s).*<mc:AlternateContent[^>]*>\\s*<mc:Choice [^>]*Requires=\"v\"[^>]*>\\s*<w:object[ >].*?<o:OLEObject [^>]*ProgID=\"Excel.Sheet.12\".*?</mc:Choice>\\s*<mc:Fallback[^>]*>.*?objectEmbed.*?</mc:Fallback>.*"));
		assertFalse(doc, doc.replaceAll("(?s)<mc:Fallback[^>]*>.*?</mc:Fallback>", "").contains("objectEmbed"));
	}
}
