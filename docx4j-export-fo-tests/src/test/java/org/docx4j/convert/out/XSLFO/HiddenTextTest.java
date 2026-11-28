package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.HiddenText;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.After;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * w:vanish (hidden text) was rendered, which pushed everything after it down the
 * page - a web form artefact at the top of a real document moved every line on
 * page 1 down 14pt (CR-001).  Word prints nothing for it, and a paragraph whose
 * runs and paragraph mark are all hidden leaves no line at all.  Both FO
 * pathways; set docx4j.convert.out.printHiddenText to render it anyway.
 */
public class HiddenTextTest extends AbstractXSLFOTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String XSL_FO = "http://www.w3.org/1999/XSL/Format";

	private static final String BODY =
			  "<w:p><w:r><w:rPr><w:vanish/></w:rPr><w:t>Haut du formulaire</w:t></w:r>"
			+     "<w:r><w:t>visible tail</w:t></w:r></w:p>"
			// a wholly hidden paragraph: hidden run, hidden paragraph mark
			+ "<w:p><w:pPr><w:rPr><w:vanish/></w:rPr></w:pPr>"
			+     "<w:r><w:rPr><w:vanish/></w:rPr><w:t>Bas du formulaire</w:t></w:r></w:p>"
			// all runs hidden but the mark is not: Word still leaves the empty line
			+ "<w:p><w:r><w:rPr><w:vanish/></w:rPr><w:t>hidden only</w:t></w:r></w:p>"
			+ "<w:p><w:r><w:t>Title</w:t></w:r></w:p>";

	@After
	public void reset() {
		Docx4jProperties.setProperty(HiddenText.PROPERTY_NAME, false);
	}

	private static org.w3c.dom.Document fo(int flags) throws Exception {
		return fo(WordprocessingMLPackage.createPackage(), BODY, flags);
	}

	private static org.w3c.dom.Document fo(WordprocessingMLPackage pkg, String body, int flags) throws Exception {
		pkg.getMainDocumentPart().setJaxbElement((Document)XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new java.io.ByteArrayInputStream(baos.toByteArray()));
	}

	/** the fo:blocks which are paragraphs of the flow */
	private static int paragraphCount(org.w3c.dom.Document doc) {
		NodeList nl = doc.getElementsByTagNameNS(XSL_FO, "flow");
		int n = 0;
		for (int i = 0; i < nl.getLength(); i++) {
			NodeList children = nl.item(i).getChildNodes();
			for (int j = 0; j < children.getLength(); j++) {
				if (children.item(j) instanceof Element
						&& "block".equals(((Element) children.item(j)).getLocalName())) n++;
			}
		}
		return n;
	}

	private void check(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(flags);
		String text = doc.getDocumentElement().getTextContent();
		assertFalse("hidden run rendered: " + text, text.contains("Haut du formulaire"));
		assertFalse("wholly hidden paragraph rendered", text.contains("Bas du formulaire"));
		assertFalse(text.contains("hidden only"));
		assertTrue("visible text lost", text.contains("visible tail"));
		assertTrue(text.contains("Title"));

		// four paragraphs, less the wholly hidden one; the one whose mark is visible stays
		assertEquals(3, paragraphCount(doc));
	}

	private void checkPrinted(int flags) throws Exception {
		Docx4jProperties.setProperty(HiddenText.PROPERTY_NAME, true);
		String text = fo(flags).getDocumentElement().getTextContent();
		assertTrue("printHiddenText did not restore it", text.contains("Haut du formulaire"));
		assertTrue(text.contains("Bas du formulaire"));
	}

	/**
	 * A run with no w:rPr of its own is hidden by its paragraph style's w:vanish, and the paragraph, its mark
	 * hidden by the style too, leaves no line; a run there which says it is not hidden is shown. Word 365, probe
	 * mcvanish1 (mv02-marks-styles, row S3), 2026-11-28. Until 17.3.7 such a run was drawn, and its paragraph kept.
	 */
	private void checkParagraphStyle(int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().add((org.docx4j.wml.Style) XmlUtils.unmarshalString(
				"<w:style " + W + " w:type=\"paragraph\" w:customStyle=\"1\" w:styleId=\"ParaHidden\"><w:name w:val=\"Para Hidden\"/>"
				+ "<w:basedOn w:val=\"Normal\"/><w:rPr><w:vanish/></w:rPr></w:style>"));
		String styled = "<w:p><w:pPr><w:pStyle w:val=\"ParaHidden\"/></w:pPr>";
		org.w3c.dom.Document doc = fo(pkg, "<w:p><w:r><w:t>Before</w:t></w:r></w:p>"
				+ styled + "<w:r><w:t>hidden by style</w:t></w:r></w:p>"
				+ styled + "<w:r><w:t>hidden part</w:t></w:r><w:r><w:rPr><w:vanish w:val=\"0\"/></w:rPr><w:t>shown part</w:t></w:r></w:p>"
				+ "<w:p><w:r><w:t>After</w:t></w:r></w:p>", flags);
		String text = doc.getDocumentElement().getTextContent();
		assertFalse("a run hidden by its paragraph style rendered: " + text, text.contains("hidden by style"));
		assertFalse(text, text.contains("hidden part"));
		assertTrue("a run which says it is not hidden lost: " + text, text.contains("shown part"));
		assertTrue(text.contains("Before"));
		assertTrue(text.contains("After"));
		// four paragraphs, less the one the style hides whole
		assertEquals(3, paragraphCount(doc));
	}

	private static final String HIDDEN_MARK = "<w:pPr><w:rPr><w:vanish/></w:rPr></w:pPr>";
	private static final String HIDDEN_RUN = "<w:r><w:rPr><w:vanish/></w:rPr><w:t>%s</w:t></w:r>";

	/** The paragraph blocks of a table cell: an fo:block or an fo:list-block, not one inside another. */
	private static java.util.List<Element> paragraphBlocks(Element cell) {
		java.util.List<Element> blocks = new java.util.ArrayList<Element>();
		for (org.w3c.dom.Node n = cell.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			String name = ((Element) n).getLocalName();
			if ("block".equals(name) || "list-block".equals(name)) blocks.add((Element) n);
			else blocks.addAll(paragraphBlocks((Element) n)); // a block-container round it
		}
		return blocks;
	}

	/**
	 * The last paragraph of a table cell keeps its line though wholly hidden, so a cell keeps at least one: it is
	 * the block of a paragraph whose runs are hidden and whose mark is not. A wholly hidden paragraph before it
	 * leaves none. Word 365, probe hidepara1 (h01-cells, T2 to T5), 2026-11-28; until 17.3.7 the cell's last
	 * paragraph went too, and a cell of nothing else collapsed.
	 */
	private void checkCells(int flags) throws Exception {
		String[] cells = {
			// the control: runs hidden, mark not, which has always kept its line
			"<w:p><w:r><w:t>one</w:t></w:r></w:p><w:p>" + String.format(HIDDEN_RUN, "hidden control") + "</w:p>",
			"<w:p><w:r><w:t>one</w:t></w:r></w:p><w:p>" + HIDDEN_MARK + String.format(HIDDEN_RUN, "hidden last") + "</w:p>",
			"<w:p>" + HIDDEN_MARK + String.format(HIDDEN_RUN, "hidden only") + "</w:p>",
			"<w:p><w:r><w:t>one</w:t></w:r></w:p><w:p>" + HIDDEN_MARK + "</w:p>",
			"<w:p>" + HIDDEN_MARK + String.format(HIDDEN_RUN, "hidden first") + "</w:p><w:p><w:r><w:t>one</w:t></w:r></w:p>" };
		int[] paragraphs = { 2, 2, 1, 2, 1 };
		StringBuilder tbl = new StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"4000\" w:type=\"dxa\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid>");
		for (String cell : cells) {
			tbl.append("<w:tr><w:tc><w:tcPr><w:tcW w:w=\"4000\" w:type=\"dxa\"/></w:tcPr>").append(cell).append("</w:tc></w:tr>");
		}
		org.w3c.dom.Document doc = fo(WordprocessingMLPackage.createPackage(), tbl.append("</w:tbl>") + "<w:p><w:r><w:t>After</w:t></w:r></w:p>", flags);
		String text = doc.getDocumentElement().getTextContent();
		assertFalse("hidden text rendered: " + text, text.contains("hidden"));
		NodeList tcs = doc.getElementsByTagNameNS(XSL_FO, "table-cell");
		assertEquals(cells.length, tcs.getLength());
		String control = null;
		for (int i = 0; i < cells.length; i++) {
			java.util.List<Element> blocks = paragraphBlocks((Element) tcs.item(i));
			assertEquals("paragraphs in cell " + i + ": " + XmlUtils.w3CDomNodeToString(tcs.item(i)), paragraphs[i], blocks.size());
			if (i == 0) control = XmlUtils.w3CDomNodeToString(blocks.get(1));
			// the kept paragraph is an empty paragraph's block, which has a line's height
			if (i >= 1 && i <= 3) assertEquals("the kept block of cell " + i, control, XmlUtils.w3CDomNodeToString(blocks.get(blocks.size() - 1)));
		}
	}

	/**
	 * A wholly hidden numbered paragraph uses up its number: the item after it is 3. Word 365, probe hidepara1
	 * (h02-numbered, L2), 2026-11-28; until 17.3.7 it was 2.
	 */
	private void checkNumbered(int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart ndp = new org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart();
		pkg.getMainDocumentPart().addTargetPart(ndp);
		ndp.setJaxbElement((org.docx4j.wml.Numbering) XmlUtils.unmarshalString("<w:numbering " + W + "><w:abstractNum w:abstractNumId=\"1\"><w:multiLevelType w:val=\"singleLevel\"/>"
				+ "<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/><w:lvlText w:val=\"%1.\"/><w:lvlJc w:val=\"left\"/></w:lvl></w:abstractNum>"
				+ "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"1\"/></w:num></w:numbering>"));
		String numbered = "<w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr>";
		org.w3c.dom.Document doc = fo(pkg, "<w:p><w:pPr>" + numbered + "</w:pPr><w:r><w:t>item A</w:t></w:r></w:p>"
				+ "<w:p><w:pPr>" + numbered + "<w:rPr><w:vanish/></w:rPr></w:pPr>" + String.format(HIDDEN_RUN, "item hidden") + "</w:p>"
				+ "<w:p><w:pPr>" + numbered + "</w:pPr><w:r><w:t>item C</w:t></w:r></w:p>", flags);
		String text = doc.getDocumentElement().getTextContent().replaceAll("[\\s\u00A0]+", " ");
		assertFalse(text, text.contains("item hidden"));
		assertTrue("the first item is 1: " + text, text.contains("1.item A"));
		assertTrue("the item after the hidden one is 3: " + text, text.contains("3.item C"));
		assertFalse("the hidden item's label drawn: " + text, text.contains("2."));
	}

	@Test
	public void cellsVisitor() throws Exception {
		checkCells(Docx4J.FLAG_NONE);
	}

	@Test
	public void cellsXslt() throws Exception {
		checkCells(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void numberedVisitor() throws Exception {
		checkNumbered(Docx4J.FLAG_NONE);
	}

	@Test
	public void numberedXslt() throws Exception {
		checkNumbered(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void paragraphStyleVisitor() throws Exception {
		checkParagraphStyle(Docx4J.FLAG_NONE);
	}

	@Test
	public void paragraphStyleXslt() throws Exception {
		checkParagraphStyle(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void visitor() throws Exception {
		check(Docx4J.FLAG_NONE);
	}

	@Test
	public void xslt() throws Exception {
		check(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void printedVisitor() throws Exception {
		checkPrinted(Docx4J.FLAG_NONE);
	}

	@Test
	public void printedXslt() throws Exception {
		checkPrinted(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}
}
