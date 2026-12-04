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
package org.docx4j.diff;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.stream.StreamResult;

import org.docx4j.XmlUtils;
import org.docx4j.wml.Body;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.pageseeder.diffx.api.Operator;
import org.pageseeder.diffx.load.DOMLoader;
import org.pageseeder.diffx.token.XMLToken;
import org.pageseeder.diffx.token.XMLTokenType;
import org.pageseeder.diffx.xml.Sequence;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * diffx's edit script for a changed range is written only when it makes well-formed, strictly nested output
 * (CR-096 phase 2); otherwise the range is written as the newer inserted and the older deleted.
 */
public class MisnestedDiffGuardTest {

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
	private static final String NS = "xmlns:w=\"" + W + "\"";

	private static String plain(int i) {
		return "<w:p><w:r><w:t>Unchanged paragraph " + i + " of the agreement.</w:t></w:r></w:p>";
	}

	private static Body body(String changed) throws Exception {
		StringBuilder b = new StringBuilder("<w:document " + NS + "><w:body>");
		b.append(plain(0)).append(plain(1)).append(changed).append(plain(2)).append(plain(3));
		return ((Document) XmlUtils.unmarshalString(b.append("</w:body></w:document>").toString())).getBody();
	}

	private static String redline(Body newer, Body older) throws Exception {
		StringWriter sw = new StringWriter();
		new Differencer().diff(newer, older, new StreamResult(sw), "test", GoldenOutputTest.fixedDate(), null, null);
		return sw.toString();
	}

	/** Each w:del (or w:delText) with a w:ins ancestor, or w:ins with a w:del ancestor */
	private static int misnested(String xml) throws Exception {
		DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
		f.setNamespaceAware(true);
		org.w3c.dom.Document d = f.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
		int n = 0;
		for (String[] pair : new String[][] { { "del", "ins" }, { "delText", "ins" }, { "ins", "del" } }) {
			NodeList list = d.getElementsByTagNameNS(W, pair[0]);
			for (int i = 0; i < list.getLength(); i++) {
				for (org.w3c.dom.Node a = list.item(i).getParentNode(); a instanceof Element; a = a.getParentNode()) {
					if (W.equals(a.getNamespaceURI()) && pair[1].equals(a.getLocalName())) { n++; break; }
				}
			}
		}
		return n;
	}

	/**
	 * pageseeder/diffx PR #13's case in WordprocessingML: the older paragraph's run has the rPr the newer
	 * paragraph's pPr holds, so the walk may match the two and write the deleted run inside the inserted pPr.
	 * The redline is well-formed, strictly nested, and keeps both texts.
	 */
	@Test
	public void aRunMatchedIntoInsertedParagraphPropertiesIsNotMisnested() throws Exception {
		Body newer = body(NEWER_P);
		Body older = body(OLDER_P);
		String out = redline(newer, older);
		assertEquals(out, 0, misnested(out));
		assertTrue(out, out.contains("New heading") && out.contains("Old bold text"));
	}

	/**
	 * A numbered, indented, justified paragraph, to which the newer adds a run holding a shape whose two forms (the
	 * DrawingML Choice, the VML Fallback) each hold a text box with a paragraph of its own.  diffx matched the older
	 * paragraph's w:pPr with the w:pPr of the Fallback's text-box paragraph, inside the inserted run: the paragraph's
	 * own properties were then recorded as none (an empty w:pPr in its w:pPrChange), and rejecting the changes lost
	 * its numbering, spacing, indents and justification.  Nothing may be matched inside an inserted element: the
	 * guard refuses that script, and the properties are diffed alone.
	 */
	@Test
	public void propertiesAreNotMatchedIntoAnInsertedTextBox() throws Exception {
		String ns = NS + " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\" xmlns:v=\"urn:schemas-microsoft-com:vml\""
				+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
				+ " xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"";
		String pPr = "<w:pPr><w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr><w:spacing w:after=\"240\"/>"
				+ "<w:ind w:left=\"540\" w:hanging=\"270\"/><w:jc w:val=\"both\"/></w:pPr>";
		String box = "<w:txbxContent><w:p><w:pPr><w:jc w:val=\"both\"/></w:pPr><w:r><w:t>Seal</w:t></w:r></w:p></w:txbxContent>";
		String shape = "<w:r><mc:AlternateContent><mc:Choice Requires=\"wps\"><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\""
				+ " simplePos=\"0\" relativeHeight=\"1\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV><wp:extent cx=\"900000\" cy=\"400000\"/>"
				+ "<wp:wrapNone/><wp:docPr id=\"1\" name=\"Oval 1\"/><wp:cNvGraphicFramePr/><a:graphic>"
				+ "<a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:cNvSpPr/><wps:spPr>"
				+ "<a:prstGeom prst=\"ellipse\"><a:avLst/></a:prstGeom></wps:spPr><wps:txbx>" + box + "</wps:txbx><wps:bodyPr/></wps:wsp></a:graphicData>"
				+ "</a:graphic></wp:anchor></w:drawing></mc:Choice><mc:Fallback><w:pict><v:oval style=\"width:70pt;height:30pt\"><v:textbox>" + box
				+ "</v:textbox></v:oval></w:pict></mc:Fallback></mc:AlternateContent></w:r>";
		String same = "<w:p><w:r><w:t>This paragraph is the same in both documents, and unlike any other.</w:t></w:r></w:p>";
		String sect = "<w:sectPr><w:pgSz w:w=\"12240\" w:h=\"15840\"/></w:sectPr>";
		Body older = ((Document) XmlUtils.unmarshalString("<w:document " + ns + "><w:body>" + same + "<w:p>" + pPr
				+ "<w:r><w:t>Signed</w:t></w:r></w:p>" + sect + "</w:body></w:document>")).getBody();
		Body newer = ((Document) XmlUtils.unmarshalString("<w:document " + ns + "><w:body>" + same + "<w:p>" + shape
				+ "<w:r><w:t>Signed and sealed by the parties</w:t></w:r></w:p>" + sect + "</w:body></w:document>")).getBody();
		String out = redline(newer, older);
		assertEquals(out, 0, misnested(out));
		java.util.regex.Matcher change = java.util.regex.Pattern.compile("(?s)<w:pPrChange [^>]*>(.*?)</w:pPrChange>").matcher(out);
		assertTrue("the older's paragraph properties are recorded: " + out, change.find());
		String recorded = change.group(1);
		assertTrue(recorded, recorded.contains("<w:numId w:val=\"1\"/>") && recorded.contains("w:after=\"240\"") && recorded.contains("w:hanging=\"270\"")
				&& recorded.contains("<w:jc w:val=\"both\"/>"));
		assertFalse("one paragraph's properties changed, no more: " + out, change.find());
		// each text box's paragraph is the newer's, unchanged in its properties
		assertEquals(out, 2, out.split("<w:txbxContent", -1).length - 1);
	}

	/** What diffx itself makes of that pair's changed paragraphs: the raw edit script, before the guard */
	static String rawProblem(String newerP, String olderP) throws Exception {
		DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
		f.setNamespaceAware(true);
		DOMLoader loader = new DOMLoader();
		loader.setConfig(Docx4jDriver.legacyConfig());
		Sequence newer = loader.load(f.newDocumentBuilder().parse(new InputSource(new StringReader(
				newerP.replaceFirst("<w:p>", "<w:p " + NS + ">")))).getDocumentElement());
		Sequence older = loader.load(f.newDocumentBuilder().parse(new InputSource(new StringReader(
				olderP.replaceFirst("<w:p>", "<w:p " + NS + ">")))).getDocumentElement());
		final List<Operator> ops = new ArrayList<Operator>();
		final List<XMLToken> toks = new ArrayList<XMLToken>();
		new org.pageseeder.diffx.algorithm.MatrixXMLAlgorithm().diff(newer.tokens(), older.tokens(),
				new org.pageseeder.diffx.api.DiffHandler<XMLToken>() {
					@Override
					public void handle(Operator operator, XMLToken token) {
						ops.add(operator.flip());
						toks.add(token);
					}
				});
		return Docx4jDriver.problemWith(ops, toks);
	}

	static final String NEWER_P = "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/><w:rPr><w:b/></w:rPr></w:pPr>"
			+ "<w:r><w:t>New heading</w:t></w:r></w:p>";
	static final String OLDER_P = "<w:p><w:r><w:rPr><w:b/></w:rPr><w:t>Old bold text</w:t></w:r></w:p>";

	@Test
	public void diffxItselfMisnestsThatPair() throws Exception {
		String problem = rawProblem(NEWER_P, OLDER_P);
		assertNotNull("diffx no longer misnests this pair: the guard test above no longer exercises the guard", problem);
	}

	/** The check itself, on edit scripts made by hand from a loaded sequence */
	@Test
	public void theCheck() throws Exception {
		List<XMLToken> tokens = tokens("<a><b>text</b></a>"); // <a> <b> text </b> </a>
		assertEquals(5, tokens.size());
		Operator M = Operator.MATCH, I = Operator.INS, D = Operator.DEL;
		assertNull(Docx4jDriver.problemWith(ops(M, M, M, M, M), tokens));
		assertNull(Docx4jDriver.problemWith(ops(I, I, I, I, I), tokens));
		assertNull(Docx4jDriver.problemWith(ops(M, D, D, D, M), tokens));
		// (not checked until CR-096 phase 5)
		String matched = Docx4jDriver.problemWith(ops(I, M, M, M, I), tokens);
		assertNotNull("matched content in an inserted element", matched);
		assertTrue(matched, matched.startsWith("not strictly nested: matched <b> inside an inserted element"));
		assertNotNull("matched text in a deleted element", Docx4jDriver.problemWith(ops(M, D, M, D, M), tokens));
		String nested = Docx4jDriver.problemWith(ops(I, D, D, D, I), tokens);
		assertNotNull(nested);
		assertTrue(nested, nested.startsWith("not strictly nested: deleted <b>"));
		String text = Docx4jDriver.problemWith(ops(D, D, I, D, D), tokens);
		assertNotNull(text);
		assertTrue(text, text.startsWith("not strictly nested: inserted text"));
		// <a> <b> text </a> </b>: an end tag closing the wrong element
		List<XMLToken> swapped = new ArrayList<XMLToken>(tokens);
		swapped.set(3, tokens.get(4));
		swapped.set(4, tokens.get(3));
		String crossed = Docx4jDriver.problemWith(ops(M, M, M, M, M), swapped);
		assertNotNull(crossed);
		assertTrue(crossed, crossed.startsWith("not well-formed: </a> closing <b>"));
		// an element left open
		String unclosed = Docx4jDriver.problemWith(ops(M, M, M, M), tokens.subList(0, 4));
		assertNotNull(unclosed);
		assertTrue(unclosed, unclosed.equals("not well-formed: <a> left open"));
	}

	/**
	 * A deleted or inserted element inside properties is a formatting difference (a w:rPrChange in the redline),
	 * wherever the properties stand: it passes, even inside an inserted cell (the w:b below). Content inside
	 * properties is still caught: a deleted table inside an inserted w:pPr (as diffx wrote one benchmark pair,
	 * not well-formed either), and text.
	 */
	@Test
	public void formattingInsidePropertiesPassesContentDoesNot() throws Exception {
		// <w:tc> <w:p> <w:r> <w:rPr> <w:b> </w:b> </w:rPr> </w:r> </w:p> </w:tc>
		List<XMLToken> cell = tokens("<w:tc " + NS + "><w:p><w:r><w:rPr><w:b/></w:rPr></w:r></w:p></w:tc>");
		assertEquals(10, cell.size());
		Operator M = Operator.MATCH, I = Operator.INS, D = Operator.DEL;
		assertNull(Docx4jDriver.problemWith(ops(I, I, I, I, D, D, I, I, I, I), cell));
		assertNull(Docx4jDriver.problemWith(ops(M, M, M, I, D, D, I, M, M, M), cell));
		// but nothing is matched inside an inserted element, properties or not (CR-096 phase 5)
		assertNotNull(Docx4jDriver.problemWith(ops(I, M, M, M, D, D, M, M, M, I), cell));
		assertNotNull(Docx4jDriver.problemWith(ops(I, I, I, M, D, D, M, I, I, I), cell));
		// the same deleted w:b, but outside any properties (straight in the run): caught
		List<XMLToken> bare = tokens("<w:tc " + NS + "><w:p><w:r><w:b/></w:r></w:p></w:tc>");
		assertNotNull(Docx4jDriver.problemWith(ops(I, M, M, D, D, M, M, I), bare));
		// <w:p> <w:pPr> <w:tbl> </w:tbl> </w:pPr> </w:p>: a deleted table inside inserted properties
		List<XMLToken> table = tokens("<w:p " + NS + "><w:pPr><w:tbl/></w:pPr></w:p>");
		String problem = Docx4jDriver.problemWith(ops(I, I, D, D, I, I), table);
		assertNotNull(problem);
		assertTrue(problem, problem.startsWith("not strictly nested: deleted <tbl>"));
		// deleted text inside inserted properties: caught
		List<XMLToken> text = tokens("<w:rPr " + NS + "><w:b>x</w:b></w:rPr>");
		assertNotNull(Docx4jDriver.problemWith(ops(I, I, D, I, I), text));
	}

	private static List<XMLToken> tokens(String xml) throws Exception {
		DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
		f.setNamespaceAware(true);
		org.w3c.dom.Document d = f.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
		Sequence s = new DOMLoader().load(d.getDocumentElement());
		List<XMLToken> out = new ArrayList<XMLToken>();
		for (XMLToken t : s.tokens()) {
			if (t.getType() != XMLTokenType.ATTRIBUTE) out.add(t);
		}
		return out;
	}

	private static List<Operator> ops(Operator... operators) {
		List<Operator> list = new ArrayList<Operator>();
		for (Operator o : operators) list.add(o);
		return list;
	}
}
