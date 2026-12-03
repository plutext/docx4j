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
		assertNull("matched content in an inserted element isn't checked", Docx4jDriver.problemWith(ops(I, M, M, M, I), tokens));
		String nested = Docx4jDriver.problemWith(ops(I, D, D, D, I), tokens);
		assertNotNull(nested);
		assertTrue(nested, nested.startsWith("not strictly nested: deleted <b>"));
		String text = Docx4jDriver.problemWith(ops(D, M, I, M, D), tokens);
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
		assertNull(Docx4jDriver.problemWith(ops(I, M, M, M, D, D, M, M, M, I), cell));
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
