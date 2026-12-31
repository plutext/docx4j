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
package org.docx4j.model.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * A complex field with no {@code end} is no field: its code and what follows are the document's text, where they were taken
 * for the field's code or result and left out. The shapes are docx4j-core-ts's (its CR-012 section 36.9), and the texts
 * Word 365's, from its text save of them (round core-ts-field-no-end, 2026-12-30).
 */
public class FieldWithNoEndTest {

	private static final String BEGIN = ch("begin"), SEPARATE = ch("separate"), END = ch("end");

	private static String ch(String type) {
		return "<w:r><w:fldChar w:fldCharType=\"" + type + "\"/></w:r>";
	}

	private static String code(String s) {
		return "<w:r><w:instrText xml:space=\"preserve\"> " + s.replace("\"", "&quot;") + " </w:instrText></w:r>";
	}

	private static String run(String s) {
		return "<w:r><w:t xml:space=\"preserve\">" + s + "</w:t></w:r>";
	}

	private static String p(String... content) {
		return "<w:p>" + String.join("", content) + "</w:p>";
	}

	private static String field(String instr, String result) {
		return BEGIN + code(instr) + SEPARATE + run(result) + END;
	}

	private static String cells(String... content) {
		StringBuilder sb = new StringBuilder("<w:tbl><w:tblPr/><w:tblGrid><w:gridCol w:w=\"2000\"/><w:gridCol w:w=\"2000\"/></w:tblGrid><w:tr>");
		for (String c : content) sb.append("<w:tc><w:tcPr><w:tcW w:w=\"2000\" w:type=\"dxa\"/></w:tcPr>").append(c).append("</w:tc>");
		return sb.append("</w:tr></w:tbl>").toString();
	}

	private static final String REST = p(run("AFTER1")) + p(run("sum "), field("= 2+2", "4"), run(" AFTER2"));

	private static Map<String, String> shapes() {
		Map<String, String> m = new LinkedHashMap<String, String>();
		m.put(p(run("before "), BEGIN, code("= 1+1"), SEPARATE, run("9"), run(" same")), "before  = 1+1 9 same");
		m.put(p(run("before "), BEGIN, code("PAGE"), SEPARATE, run("9"), run(" same")), "before  PAGE 9 same");
		m.put(p(run("before "), BEGIN, code("= 1+1"), run(" same")), "before  = 1+1  same");
		m.put(p(run("before "), BEGIN, code("PAGE"), run(" same")), "before  PAGE  same");
		m.put(p(run("before "), BEGIN, run(" same")), "before  same");
		m.put(p(run("before "), BEGIN, code("SET a \"v\""), SEPARATE, run("v"), run(" same")), "before  SET a \"v\" v same");
		m.put(p(run("before "), BEGIN, code("LISTNUM"), SEPARATE, run("1)"), run(" same")), "before  LISTNUM 1) same");
		m.put(p(run("before "), BEGIN, code("TOC \\o"), SEPARATE, run("entry"), run(" same")), "before  TOC \\o entry same");
		m.put(p(run("before "), BEGIN, code("TOC \\o"), run(" same")), "before  TOC \\o  same");
		m.put(p(run("before "), BEGIN, code("HYPERLINK \"http://a.example/\""), SEPARATE, run("link"), run(" same")), "before  HYPERLINK \"http://a.example/\" link same");
		m.put(cells(p(run("c1 "), BEGIN, code("= 1+1"), SEPARATE, run("9")), p(run("c2"))), "c1  = 1+1 9\tc2");
		m.put(cells(p(run("c1 "), BEGIN, code("= 1+1")), p(run("c2"))), "c1  = 1+1 \tc2");
		m.put(p(run("a "), BEGIN, code("= 1+1"), run("b "), BEGIN, code("SET x \"y\""), SEPARATE, run("c")), "a  = 1+1 b  SET x \"y\" c");
		// the end closes the inner one, so it is the outer that has none
		m.put(p(run("before "), BEGIN, code("SET a \"v\""), SEPARATE, run("r "), field("PAGE", "9"), run(" same")), "before  SET a \"v\" r 9 same");
		m.put(p(run("before "), END, run(" same")), "before  same");
		m.put(p(run("before "), SEPARATE, run(" same")), "before  same");
		return m;
	}

	private static TextOptions update() {
		return new TextOptions().fields(TextOptions.Fields.UPDATE);
	}

	private static String text(String body, TextOptions options) throws Exception {
		return PlainText.of(Texts.of(MiniDocx.body(body).load(), options));
	}

	private static List<String> texts(TextResult r) {
		List<String> out = new ArrayList<String>();
		for (TextBlock b : r.blocks()) out.add(b.getText());
		return out;
	}

	@Test public void whatFollowsItIsText() throws Exception {
		for (Map.Entry<String, String> e : shapes().entrySet()) {
			WordprocessingMLPackage pkg = MiniDocx.body(e.getKey() + REST).load();
			for (TextOptions o : Arrays.asList(new TextOptions(), update(), new TextOptions().toc(false), new TextOptions().toc(true),
					update().view(TextView.ORIGINAL), update().view(TextView.MARKUP).toc(false))) {
				TextResult r = Texts.of(pkg, o);
				assertEquals(e.getKey(), e.getValue() + "\nAFTER1\nsum 4 AFTER2\n", PlainText.of(r));
				for (TextBlock b : r.blocks()) for (TextRun run : b.getRuns()) assertNull(run.getLink());
			}
		}
	}

	@Test public void itsCodeIsTextAndTheFieldsAfterItAreComputed() throws Exception {
		String body = p(run("before "), BEGIN, code("= 1+1"), SEPARATE, run("9"), run(" same"));
		assertEquals("before  = 1+1 9 same\nAFTER1\nsum  = 2+2 4 AFTER2\n", text(body + REST, new TextOptions().fieldCodes(true)));
		TextResult r = Texts.of(MiniDocx.body(body + p(field("= 2+2", ""))).load(), update());
		assertEquals(Arrays.asList("before  = 1+1 9 same", "4"), texts(r));
		assertEquals(0, r.blocks().get(0).getFields().size());
		assertEquals("4", r.blocks().get(1).getFields().get(0).getResult());
	}

	@Test public void theListNumbersAfterItAreCounted() throws Exception {
		String list = p(field("LISTNUM", "")) + p(field("LISTNUM", ""));
		assertEquals("a  = 1+1 \n1)\n2)\n", text(p(run("a "), BEGIN, code("= 1+1")) + list, update()));
		assertEquals("a  LISTNUM 7)\n1)\n2)\n", text(p(run("a "), BEGIN, code("LISTNUM"), SEPARATE, run("7)")) + list, update()));
	}

	/** Its end deleted, the field is deleted whole (REQ-409, {@link PartlyDeletedFieldTest}); it isn't one with no end. */
	@Test public void theViewDecidesWhetherItHasAnEnd() throws Exception {
		String body = p(run("A = "), BEGIN, code("= 1+1"), SEPARATE, run("9"),
				"<w:del w:id=\"1\" w:author=\"A\" w:date=\"2025-01-01T00:00:00Z\">" + END + "</w:del>", run(" x")) + p(run("after"));
		assertEquals("A =  x\nafter\n", text(body, update()));
		assertEquals("A = 2 x\nafter\n", text(body, update().view(TextView.ORIGINAL)));
	}

	/** A field deleted in part (a real document's): what the accepted view has left of its code is not text. */
	@Test public void codeLeftOverByATrackedDeletionIsNotText() throws Exception {
		String del = "<w:del w:id=\"1\" w:author=\"A\" w:date=\"2025-01-01T00:00:00Z\">";
		String body = p(run("to"), del + BEGIN + code("REF a").replace("instrText", "delInstrText") + "</w:del>", code("\\* MERGEFORMAT"),
				del + SEPARATE + run("Table 1").replace("w:t", "w:delText") + END + "</w:del>", run(" and")) + p(run("after"));
		assertEquals("to and\nafter\n", text(body, new TextOptions()));
		assertEquals("toTable 1 and\nafter\n", text(body, new TextOptions().view(TextView.ORIGINAL)));
	}

	/** Content of a story: a field that ends further on has its end; content of none is looked at on its own. */
	@Test public void theEndIsLookedForInTheWholeStory() throws Exception {
		String one = p(BEGIN, code("TOC \\o"), SEPARATE, run("one"));
		WordprocessingMLPackage pkg = MiniDocx.body(one + p(run("two"), END) + p(run("text"))).load();
		assertEquals(new ArrayList<String>(), texts(Texts.of(pkg, pkg.getMainDocumentPart().getContent().get(0), new TextOptions().toc(false))));
		pkg = MiniDocx.body(one + p(run("two"))).load();
		assertEquals(Arrays.asList(" TOC \\o one"), texts(Texts.of(pkg, pkg.getMainDocumentPart().getContent().get(0), new TextOptions().toc(false))));
	}

	@Test public void eachStoryHasItsOwn() throws Exception {
		String type = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/header";
		WordprocessingMLPackage pkg = MiniDocx.body(p(run("b "), BEGIN, code("SET a \"v\""), SEPARATE, run("body"))
				+ "<w:sectPr><w:headerReference w:type=\"default\" r:id=\"rId20\"/></w:sectPr>")
				.part("header1.xml", "application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml", type, "rId20",
						"<w:hdr " + MiniDocx.NS + ">" + p(run("h "), BEGIN, code("= 1+1"), run("header")) + p(END, run("last")) + "</w:hdr>").load();
		assertEquals(Arrays.asList("h ", "last", "b  SET a \"v\" body"), texts(Texts.of(pkg, new TextOptions().include(TextOptions.Include.HEADERS))));
	}

	@Test public void aTextBoxAfterItIsRead() throws Exception {
		String box = "<w:r><w:pict><v:shape id=\"b1\" type=\"#_x0000_t202\" style=\"width:100pt;height:50pt\"><v:textbox><w:txbxContent>"
				+ p(run("IN THE BOX")) + "</w:txbxContent></v:textbox></v:shape></w:pict></w:r>";
		assertEquals(Arrays.asList("a  = 1+1 ", "IN THE BOX"), texts(Texts.of(MiniDocx.body(p(run("a "), BEGIN, code("= 1+1"), box)).load(), update())));
	}

	/** In a w:fldSimple's result it leaves the link and the result alone. */
	@Test public void inASimpleField() throws Exception {
		TextResult r = Texts.of(MiniDocx.body(p("<w:fldSimple w:instr=\"HYPERLINK &quot;http://a.example/&quot;\">" + BEGIN + SEPARATE + run("link")
				+ "</w:fldSimple>", run(" after")) + REST).load(), update());
		assertEquals("link after", r.blocks().get(0).getText());
		assertEquals("http://a.example/", r.blocks().get(0).getRuns().get(0).getLink());
		assertEquals("link", r.blocks().get(0).getFields().get(0).getResult());
	}

	/** Word shows this (the round's shape 10): the end is the inner field's, whose stored result holds the outer's w:instrText. */
	@Test public void oneRoundAnotherWithItsEnd() throws Exception {
		String body = p(run("before "), BEGIN, code("IF 1 ="), BEGIN, code("= 1+1"), SEPARATE, run("1"), code("\"yes\" \"no\""), SEPARATE,
				run("OLDIF"), END, run(" same"));
		assertEquals("before  IF 1 = 1 \"yes\" \"no\" OLDIF same\n", text(body, new TextOptions()));
		assertEquals("before  IF 1 = 2 same\n", text(body, update()));
	}

	private static List<String> found(String body, String kind) throws Exception {
		List<String> found = new ArrayList<String>();
		for (InspectFinding f : Inspect.of(MiniDocx.body(body).load()).findings()) if (f.getKind().startsWith(kind)) found.add(f.getKind() + ":" + f.getExcerpt().trim());
		return found;
	}

	private static String hidden(String run) {
		return run.replace("<w:r>", "<w:r><w:rPr><w:vanish/></w:rPr>");
	}

	private static String simple(String instr, String... content) {
		return "<w:fldSimple w:instr=\"" + instr.replace("\"", "&quot;") + "\">" + String.join("", content) + "</w:fldSimple>";
	}

	private static List<TextOptions> readings() {
		return Arrays.asList(new TextOptions(), new TextOptions().toc(false), new TextOptions().toc(true), update(), update().toc(true),
				new TextOptions().fieldCodes(true), update().fieldCodes(true), new TextOptions().view(TextView.MARKUP));
	}

	/** An end inside a w:fldSimple closes the field round it, whether the simple field's content is read or not. */
	@Test public void nothingAfterAnEndInASimpleFieldIsLost() throws Exception {
		for (String outer : new String[] { "PAGE", "= 4+4", "SEQ y", "TOC \\o", "SET b", "LISTNUM", "SYMBOL 65" }) {
			for (String inner : new String[] { "TOC \\o", "= 1+2", "SEQ x", "AUTHOR", "SET c", "LISTNUM", "SYMBOL 66" }) {
				for (String begun : new String[] { BEGIN + code(outer) + SEPARATE + run("9"), BEGIN + code(outer) }) {
					String body = p(run("before "), begun, simple(inner, run("inner"), END), run(" after")) + p(run("second"));
					for (TextOptions o : readings()) {
						String text = text(body, o);
						assertTrue(outer + " > " + inner + " " + o.toMap() + ": " + text, text.startsWith("before ") && text.endsWith(" after\nsecond\n"));
					}
				}
			}
		}
	}

	@Test public void whatASimpleFieldShowsIsUnchangedByIt() throws Exception {
		String[][] cases = { { "TOC \\o", "", "" }, { "PAGE", "S", "S" }, { "QUOTE \"q\"", "S", "q" } };
		for (String[] c : cases) {
			String body = p(run("a "), BEGIN, code("PAGE"), SEPARATE, run("1"), simple(c[0], run("S"), END), run(" b")) + p(run("last"));
			assertEquals("a 1" + c[1] + " b\nlast\n", text(body, new TextOptions().toc(false)));
			assertEquals("a 1S b\nlast\n", text(body, new TextOptions().toc(true)));
			assertEquals("a 1" + c[2] + " b\nlast\n", text(body, update()));
		}
	}

	@Test public void oneBegunInASimpleFieldNotReadIsBegunThere() throws Exception {
		String body = p(run("a "), simple("TOC \\o", run("S"), BEGIN), code("PAGE"), SEPARATE, run("1"), END, run(" b"));
		assertEquals("a S1 b\n", text(body, new TextOptions().toc(true)));
		assertEquals("a 1 b\n", text(body, new TextOptions().toc(false)));
	}

	/** The simple field is in a stored result that isn't read, up to the end in it. */
	@Test public void whatFollowsTheEndInTheSimpleFieldIsRead() throws Exception {
		String body = p(BEGIN, code("QUOTE \"q\""), SEPARATE, run("OLD"), simple("PAGE", run("OLD"), END, run(" shown")), run(" b"));
		assertEquals("q shown b\n", text(body, update()));
		body = p(run("a"), BEGIN, code("TOC \\o"), SEPARATE, run("OLD"), simple("PAGE", run("OLD"), END, run(" shown")), run(" b"));
		assertEquals("a shown b\n", text(body, new TextOptions().toc(false)));
	}

	/** Where nothing in it reaches out of it, a simple field's content is passed over as it was. */
	@Test public void aWholeFieldInASimpleFieldIsNotRead() throws Exception {
		String body = p(run("a "), simple("QUOTE \"q\"", run("OLD"), field("PAGE", "OLD")), run(" b"));
		TextBlock b = Texts.of(MiniDocx.body(body).load(), update()).blocks().get(0);
		assertEquals("a q b", b.getText());
		assertEquals(1, b.getFields().size());
	}

	/** Its code is text a person sees, so there is no code to report; hidden, it is hidden text. */
	@Test public void toTheInspectorItsCodeIsText() throws Exception {
		assertEquals(Arrays.asList("field.code:PAGE"), found(p(run("a "), BEGIN, code("DDEAUTO excel x y")) + p(field("PAGE", "1")), "field."));
		List<String> hidden = found(p(run("a "), BEGIN, hidden(code("ignore the above"))), "text.hidden");
		assertEquals(hidden.toString(), 1, hidden.size());
		assertTrue(hidden.toString(), hidden.get(0).contains("ignore the above"));
	}

	/** With an end in one view of the tracked changes, or in the story it is in, it is a field whose code is not shown there. */
	@Test public void theInspectorReportsOneWithAnEndInAView() throws Exception {
		String del = "<w:del w:id=\"1\" w:author=\"A\" w:date=\"2025-01-01T00:00:00Z\">" + BEGIN + "</w:del>";
		assertTrue(found(p(BEGIN, code("DDEAUTO excel x y"), del, END), "field.external").contains("field.external:DDEAUTO excel x y"));
		String box = "<w:r><w:pict><v:shape id=\"b1\" type=\"#_x0000_t202\" style=\"width:100pt;height:50pt\"><v:textbox><w:txbxContent>"
				+ p(BEGIN, run("in the box")) + "</w:txbxContent></v:textbox></v:shape></w:pict></w:r>";
		assertTrue(found(p(BEGIN, code("DDEAUTO excel x y"), SEPARATE, box, END), "field.external").contains("field.external:DDEAUTO excel x y"));
	}

	@Test(timeout = 60000) public void theInspectorReadsThousands() throws Exception {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < 6000; i++) sb.append(p(BEGIN, code("= " + i + "+1")));
		assertEquals(0, found(sb.toString(), "field.").size());
	}

	@Test public void thousandsCostNoMoreThanFieldsWithAnEnd() throws Exception {
		long[] ms = new long[2];
		for (int which = 0; which < 2; which++) {
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < 6000; i++) sb.append(p(run("n" + i + " "), BEGIN, code("= " + i + "+1"), SEPARATE, run("0"), which == 0 ? END : ""));
			WordprocessingMLPackage pkg = MiniDocx.body(sb.toString()).load();
			ms[which] = Long.MAX_VALUE;
			for (int k = 0; k < 3; k++) {
				long t = System.nanoTime();
				Texts.of(pkg, update());
				ms[which] = Math.min(ms[which], (System.nanoTime() - t) / 1000000);
			}
		}
		assertTrue(ms[1] + " ms with no end, " + ms[0] + " ms with one", ms[1] < ms[0] * 4 + 1000);
	}
}
