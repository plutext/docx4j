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
package org.docx4j.model.datastorage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.Map;

import javax.xml.transform.Templates;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;

import org.docx4j.XmlUtils;
import org.docx4j.model.datastorage.RemovalHandler.Quantifier;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.BoundedRun;
import org.docx4j.utils.ResourceUtils;
import org.junit.Test;
import org.xml.sax.InputSource;

/**
 * A table in a text box, through the two OpenDoPE stylesheets which keep a cell ending with a paragraph.  A text
 * box's content (w:txbxContent) stands in a run, so under a w:p, and the integrity stylesheet's template for a
 * content control in a cell takes no control under a w:p: there a control with nothing in it is left with nothing,
 * where in a table of the body it is given a paragraph.  So the cell in the text box which ends with such a control
 * doesn't end with a paragraph, and is given one after the control.  What the stylesheet works out from the cell
 * as it stands has to say so: as rewritten for 17.3.8 it took the control for filled wherever it stood, and the
 * cell got nothing.
 */
public class OpenDoPETablesInTextBoxesTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:w15=\"http://schemas.microsoft.com/office/word/2012/wordml\""
			+ " xmlns:v=\"urn:schemas-microsoft-com:vml\""
			+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
			+ " xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\""
			+ " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"";

	private static final String EMPTY_CONTROL = "<w:sdt><w:sdtPr><w:tag w:val=\"plain\"/><w:id w:val=\"7\"/></w:sdtPr><w:sdtContent/></w:sdt>";

	private static String sdt(String tag, String content) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"" + tag + "\"/><w:id w:val=\"7\"/></w:sdtPr><w:sdtContent>" + content
				+ "</w:sdtContent></w:sdt>";
	}

	private static String p(String text) {
		return "<w:p><w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	private static String table(String cellContent) {
		return "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"2000\" w:type=\"dxa\"/></w:tcPr>" + cellContent + "</w:tc></w:tr></w:tbl>";
	}

	/** A VML text box (v:textbox) holding these blocks, as a run's content */
	private static String vml(String blocks) {
		return "<w:pict><v:shape style=\"width:200pt;height:100pt\"><v:textbox><w:txbxContent>" + blocks
				+ "</w:txbxContent></v:textbox></v:shape></w:pict>";
	}

	/** A DrawingML text box (wps:txbx) holding these blocks, as a run's content */
	private static String wps(String blocks) {
		return "<w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\"><wp:extent cx=\"2000000\" cy=\"1000000\"/>"
				+ "<wp:docPr id=\"1\" name=\"Text Box 1\"/><a:graphic>"
				+ "<a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp>"
				+ "<wps:cNvSpPr txBox=\"1\"/><wps:spPr/><wps:txbx><w:txbxContent>" + blocks + "</w:txbxContent></wps:txbx><wps:bodyPr/>"
				+ "</wps:wsp></a:graphicData></a:graphic></wp:inline></w:drawing>";
	}

	private static String inParagraph(String runContent) {
		return "<w:p><w:r>" + runContent + "</w:r></w:p>";
	}

	private static WordprocessingMLPackage document(String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		return pkg;
	}

	private static String bodyOf(WordprocessingMLPackage pkg) {
		String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
		xml = xml.substring(xml.indexOf("<w:body>") + "<w:body>".length(), xml.lastIndexOf("</w:body>"));
		return xml.replaceAll(" xmlns:[a-zA-Z0-9]+=\"[^\"]*\"", "");
	}

	/** The body after the integrity step, as XML without the namespace declarations */
	private static String integrity(String body) throws Exception {
		final WordprocessingMLPackage pkg = document(body);
		return BoundedRun.completes("OpenDoPEIntegrity", () -> {
			new OpenDoPEIntegrity().process(pkg);
			return bodyOf(pkg);
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
	}

	/** The body with every content control removed */
	private static String removal(String body) throws Exception {
		final WordprocessingMLPackage pkg = document(body);
		return BoundedRun.completes("RemovalHandler", () -> {
			new RemovalHandler().removeSDTs(pkg, Quantifier.ALL);
			return bodyOf(pkg);
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
	}

	private static int count(String xml, String s) {
		int n = 0;
		for (int i = xml.indexOf(s); i >= 0; i = xml.indexOf(s, i + 1)) n++;
		return n;
	}

	// ------------------------------------------------------------------ integrity

	/** The cell: a table, then a control with nothing in it */
	private static final String CELL = table(p("INNER")) + EMPTY_CONTROL;

	/** In the body the control is given a paragraph, and that is what the cell ends with */
	@Test
	public void inTheBodyTheEmptyControlIsFilled() throws Exception {
		String xml = integrity(table(CELL) + p("AFTER"));
		assertTrue(xml, xml.contains("<w:sdtContent><w:p/></w:sdtContent></w:sdt></w:tc>"));
		assertEquals(xml, 1, count(xml, "<w:p/>"));
	}

	/** In a VML text box the control is left as it is, and the cell is given its paragraph after it */
	@Test
	public void inAVmlTextBoxTheCellEndsWithAParagraphAfterItsEmptyControl() throws Exception {
		String xml = integrity(inParagraph(vml(table(CELL) + p("AFTER"))));
		assertTrue(xml, xml.contains("<w:sdtContent/></w:sdt><w:p/></w:tc>"));
		assertEquals(xml, 1, count(xml, "<w:p/>"));
	}

	/** The same in a DrawingML text box */
	@Test
	public void inADrawingMLTextBoxTheCellEndsWithAParagraphAfterItsEmptyControl() throws Exception {
		String xml = integrity(inParagraph(wps(table(CELL) + p("AFTER"))));
		assertTrue(xml, xml.contains("<w:txbxContent>"));
		assertTrue(xml, xml.contains("<w:sdtContent/></w:sdt><w:p/></w:tc>"));
		assertEquals(xml, 1, count(xml, "<w:p/>"));
	}

	/** The same where the text box is both, in the branches of an mc:AlternateContent: each branch's cell is given one */
	@Test
	public void inBothBranchesOfAnAlternateContentTheCellEndsWithAParagraph() throws Exception {
		String xml = integrity(inParagraph("<mc:AlternateContent><mc:Choice Requires=\"wps\">" + wps(table(CELL) + p("AFTER"))
				+ "</mc:Choice><mc:Fallback>" + vml(table(CELL) + p("AFTER")) + "</mc:Fallback></mc:AlternateContent>"));
		assertEquals(xml, 2, count(xml, "<w:txbxContent>"));
		assertEquals(xml, 2, count(xml, "<w:sdtContent/></w:sdt><w:p/></w:tc>"));
		assertEquals(xml, 2, count(xml, "<w:p/>"));
	}

	/** The control inside a control, inside custom XML, and alone in the cell: the cell is given its paragraph each time */
	@Test
	public void inATextBoxAnEmptyControlHoweverWrappedIsNoParagraph() throws Exception {
		String[] cells = { EMPTY_CONTROL, p("A") + sdt("od:condition=c1", EMPTY_CONTROL),
				p("A") + "<w:customXml w:element=\"e\">" + EMPTY_CONTROL + "</w:customXml>",
				p("A") + "<w:sdt><w:sdtPr><w:id w:val=\"8\"/></w:sdtPr></w:sdt>" };
		for (String content : cells) {
			String xml = integrity(inParagraph(vml(table(content) + p("AFTER"))));
			String cell = xml.substring(0, xml.lastIndexOf("</w:tc>"));
			assertTrue(content + " -> " + xml, cell.endsWith("<w:p/>"));
			assertEquals(content + " -> " + xml, 1, count(xml, "<w:p/>"));
		}
	}

	/** A cell in a text box which ends with a paragraph, bare or in a control, is given nothing */
	@Test
	public void inATextBoxACellWhichEndsWithAParagraphIsLeftAsItIs() throws Exception {
		String[] cells = { p("A"), EMPTY_CONTROL + p("A"), table(p("INNER")) + sdt("plain", p("A")),
				sdt("plain", EMPTY_CONTROL + p("A")) };
		for (String content : cells) {
			String xml = integrity(inParagraph(vml(table(content) + p("AFTER"))));
			assertEquals(content + " -> " + xml, 0, count(xml, "<w:p/>"));
		}
	}

	/**
	 * A table in a cell of a table in a text box in a cell of a table of the body: the control in the innermost
	 * cell is under a w:p still, and left; the one in the body's own cell, beside the text box's paragraph, is filled.
	 */
	@Test
	public void theBodysCellsAroundATextBoxAreAsBefore() throws Exception {
		String xml = integrity(table(inParagraph(vml(table(CELL) + p("AFTER"))) + EMPTY_CONTROL) + p("END"));
		assertEquals(xml, 1, count(xml, "<w:sdtContent/></w:sdt><w:p/></w:tc>"));
		assertEquals(xml, 1, count(xml, "<w:sdtContent><w:p/></w:sdtContent></w:sdt></w:tc>"));
		assertEquals(xml, 2, count(xml, "<w:p/>"));
	}

	// ------------------------------------------------------------------ the stylesheet, on content JAXB wouldn't hold

	/** The integrity stylesheet on this body, nothing met before but the comment, footnote and endnote of id 5 */
	private static String stylesheet(String body) throws Exception {
		Templates xslt = XmlUtils.getTransformerTemplate(
				new StreamSource(ResourceUtils.getResource("org/docx4j/model/datastorage/OpenDoPEIntegrity.xslt")));
		// an instance which has converted a part: it holds what it has met
		OpenDoPEIntegrity met = new OpenDoPEIntegrity();
		met.process(document("<w:p><w:r><w:commentReference w:id=\"5\"/></w:r><w:r><w:footnoteReference w:id=\"5\"/></w:r>"
				+ "<w:r><w:endnoteReference w:id=\"5\"/></w:r></w:p>"));
		org.w3c.dom.Document doc = XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>")));
		Map<String, Object> params = new HashMap<String, Object>();
		params.put("OpenDoPEIntegrity", met);
		StringWriter out = new StringWriter();
		XmlUtils.transform(doc, xslt, params, new StreamResult(out));
		return out.toString().replaceAll(">\\s+<", "><").replaceAll(" xmlns:[a-zA-Z0-9]+=\"[^\"]*\"", "");
	}

	/**
	 * A control whose only content is a reference met before, standing where a block should: the reference is
	 * dropped, and the control, left with nothing, is given a paragraph (it was kept with nothing in it).
	 */
	@Test
	public void aControlLeftWithNothingWhenAReferenceInItIsDropped() throws Exception {
		for (String reference : new String[] { "commentReference", "footnoteReference", "endnoteReference" }) {
			String xml = stylesheet(table(p("A") + sdt("plain", "<w:" + reference + " w:id=\"5\"/>")));
			assertFalse(xml, xml.contains(reference));
			assertTrue(xml, xml.contains("<w:sdtContent><w:p/></w:sdtContent></w:sdt></w:tc>"));
			assertEquals(xml, 1, count(xml, "<w:p/>"));

			xml = stylesheet(table(p("A") + sdt("plain", "<w:" + reference + " w:id=\"6\"/>")));
			assertTrue("one not met before is kept: " + xml, xml.contains(reference));
			assertEquals(xml, 1, count(xml, "<w:p/>")); // the cell's, after the control
		}
	}

	/**
	 * A control in a row which holds a row, and in that a control: the inner one stands a row deeper than its
	 * table, where no template gives it a cell, so the outer one holds no cell and is given one (it was taken to
	 * hold the inner one's).
	 */
	@Test
	public void aControlInARowWhichHoldsARowIsGivenACell() throws Exception {
		String xml = stylesheet("<w:tbl><w:tblPr/><w:tr><w:tc>" + p("FIRST") + "</w:tc>"
				+ sdt("od:repeat=r1", "<w:tr>" + sdt("od:condition=c1", "") + "</w:tr>") + "</w:tr></w:tbl>");
		assertEquals(xml, 2, count(xml, "<w:tc>"));
		assertTrue(xml, xml.contains("<w:sdtContent><w:tc><w:p/></w:tc></w:sdtContent>"));
	}

	// ------------------------------------------------------------------ removal

	/** Every control removed: the cell in a text box which ended with one is given a paragraph, in each kind of box */
	@Test
	public void removalEndsACellInATextBoxWithAParagraph() throws Exception {
		String cell = table(p("INNER")) + sdt("od:xpath=x1", "");
		for (String box : new String[] { vml(table(cell) + p("AFTER")), wps(table(cell) + p("AFTER")) }) {
			String xml = removal(inParagraph(box));
			assertEquals(xml, 0, count(xml, "<w:sdt>"));
			assertTrue(xml, xml.contains("</w:tbl><w:p/></w:tc>"));
			assertEquals(xml, 1, count(xml, "<w:p/>"));
		}
		// and one which ends with a control holding a paragraph is given nothing: the paragraph is left where the control was
		String xml = removal(inParagraph(vml(table(table(p("INNER")) + sdt("od:condition=c1", p("KEPT"))) + p("AFTER"))));
		assertEquals(xml, 0, count(xml, "<w:sdt>"));
		assertEquals(xml, 0, count(xml, "<w:p/>"));
		assertTrue(xml, xml.contains("KEPT"));
	}
}
