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
package org.docx4j.model.listnumbering;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.model.text.TextOptions;
import org.docx4j.model.text.TextView;
import org.docx4j.model.text.Texts;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart;
import org.docx4j.utils.ResourceUtils;
import org.docx4j.wml.Numbering;
import org.junit.Test;

/**
 * Numbers where tracked changes are shown, as Word 365 prints them (round delcount-w1, 29 December 2026): a deleted
 * paragraph, or a move's source, has its number in the original; any other, its number once the changes are accepted
 * (WD REQ-510).  Until 17.3.10 all were counted together.
 */
public class TrackedNumberTest {

	private static final String W = " xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'";
	private static final String REV = " w:id='1' w:author='A' w:date='2026-12-29T00:00:00Z'";

	/** The numbers Word prints, in order, but for dc3's; for a live paragraph whose number changed, the new one of the two it prints. */
	private static final String[][] WORD = {
			{ "dc1-one-level", "A 1. 2. 2. 4. 3.; B 1. 1. 3. 2.; C 1. 2. 3. 4. 5. 3.; E 1. 2. 2. 4. 5. 3.; F 1. 2. 2. 3. 4. 4.; G 1. 2. 1. 2. 3.; H 1. 2. 3." },
			{ "dc2-levels-moves", "J 1. (a) 2. (b) (c) (c) (d) 2. (a); K 1. (a) (b) (a) 2. (a) 2.; N 1. 2. 2. 3. 4.; P 1. 2. 3. 4. 4. 5." },
			// Word prints Q 1. 1. 1. and S3 2.: a w:startOverride applies again after a deleted item no live one has preceded.  Not followed
			{ "dc3-start-override", "Q 1. 2. 3.; R 1. 2. 2. 4. 5. 3.; S 1. 1. 3. 2." },
			{ "dc4-headings", "U 1 1.1 1.2 1.2 2 2.1 2 2.1 3 4 4" } };

	private static WordprocessingMLPackage probe(String name) throws Exception {
		return WordprocessingMLPackage.load(ResourceUtils.getResource("numbering-tracked/" + name + ".docx"));
	}

	/** Each item's number, by its marker ("A2 deleted"), list by list. */
	private static String numbers(String text) {
		StringBuilder sb = new StringBuilder();
		String list = "";
		Matcher m = Pattern.compile("(\\(?[0-9a-z.]+\\)?)\\s+(?:\\{\\+\\+|\\{--)?([A-Z])\\d+ (?:live|deleted|inserted|move|text|mark)").matcher(text);
		while (m.find()) {
			if (!m.group(2).equals(list)) sb.append(sb.length() == 0 ? "" : "; ").append(list = m.group(2));
			sb.append(' ').append(m.group(1));
		}
		return sb.toString();
	}

	@Test
	public void theTextsMarkupView() throws Exception {
		for (String[] w : WORD) assertEquals(w[0], w[1], numbers(Texts.plainText(probe(w[0]), TextOptions.of(TextView.MARKUP))));
	}

	/** Word's own text save has the accepted numbers. */
	@Test
	public void theAcceptedView() throws Exception {
		assertEquals("A 1. 2. 3.; B 1. 2.; C 1. 2. 3.; E 1. 2. 3.; F 1. 2. 3. 4.; G 1. 2. 3.",
				numbers(Texts.plainText(probe("dc1-one-level"), TextOptions.of(TextView.ACCEPTED))));
	}

	@Test
	public void html() throws Exception {
		for (int flags : new int[] { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL }) {
			for (String[] w : WORD) {
				HTMLSettings settings = Docx4J.createHTMLSettings();
				settings.setOpcPackage(probe(w[0]));
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				Docx4J.toHTML(settings, out, flags);
				assertEquals(w[0], w[1], numbers(out.toString("UTF-8").replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ")));
			}
		}
	}

	private static String list(String... marks) throws Exception {
		WordprocessingMLPackage pkg = numbered("");
		for (String mark : marks) pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(item("", mark, "x")));
		return Texts.plainText(pkg, TextOptions.of(TextView.MARKUP)).replace("\n", " ").trim();
	}

	private static String item(String style, String mark, String text) {
		return "<w:p" + W + "><w:pPr>" + style + "<w:numPr><w:ilvl w:val='0'/><w:numId w:val='1'/></w:numPr>"
				+ (mark.isEmpty() ? "" : "<w:rPr><w:" + mark + REV + "/></w:rPr>") + "</w:pPr><w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	private static WordprocessingMLPackage numbered(String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		NumberingDefinitionsPart ndp = new NumberingDefinitionsPart();
		ndp.setJaxbElement((Numbering) XmlUtils.unmarshalString("<w:numbering" + W + "><w:abstractNum w:abstractNumId='0'>"
				+ "<w:lvl w:ilvl='0'><w:start w:val='1'/><w:numFmt w:val='decimal'/><w:suff w:val='space'/><w:lvlText w:val='%1.'/></w:lvl></w:abstractNum>"
				+ "<w:num w:numId='1'><w:abstractNumId w:val='0'/></w:num></w:numbering>"));
		pkg.getMainDocumentPart().addTargetPart(ndp);
		if (!body.isEmpty()) pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(body));
		return pkg;
	}

	@Test
	public void inATableCellAndANote() throws Exception {
		WordprocessingMLPackage pkg = numbered("<w:tbl" + W + "><w:tblPr/><w:tblGrid><w:gridCol w:w='3000'/></w:tblGrid><w:tr><w:tc>"
				+ item("", "", "one") + item("", "del", "gone") + "</w:tc></w:tr><w:tr><w:tc>" + item("", "", "two") + "</w:tc></w:tr></w:tbl>");
		String text = Texts.plainText(pkg, TextOptions.of(TextView.MARKUP));
		assertTrue(text, text.contains("1. one") && text.contains("2. gone") && text.contains("2. two"));

		pkg = numbered("<w:p" + W + "><w:r><w:t>body</w:t></w:r><w:r><w:footnoteReference w:id='2'/></w:r></w:p>");
		org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart notes = new org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart();
		notes.setJaxbElement((org.docx4j.wml.CTFootnotes) XmlUtils.unmarshalString("<w:footnotes" + W + "><w:footnote w:id='2'>"
				+ item("", "", "one") + item("", "del", "gone") + item("", "", "two") + "</w:footnote></w:footnotes>", org.docx4j.jaxb.Context.jc, org.docx4j.wml.CTFootnotes.class));
		pkg.getMainDocumentPart().addTargetPart(notes);
		text = Texts.plainText(pkg, TextOptions.of(TextView.MARKUP));
		assertTrue(text, text.contains("1. [1]one") && text.contains("2. gone") && text.contains("2. two"));
	}

	/** A heading after a deleted one has its accepted number in a table of contents docx4j writes. */
	@Test
	public void theTableOfContents() throws Exception {
		WordprocessingMLPackage pkg = numbered("");
		String heading = "<w:pStyle w:val='Heading1'/>";
		for (String[] h : new String[][] { { "", "First" }, { "del", "Gone" }, { "", "Second" } }) {
			pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(item(heading, h[0], h[1])));
		}
		pkg.getMainDocumentPart().getPropertyResolver().activateStyle("Heading1");
		org.docx4j.toc.TocGenerator generator = new org.docx4j.toc.TocGenerator(pkg);
		generator.generateToc(0, " TOC \\o \"1-3\" \\h \\z \\u ", true);
		String toc = org.docx4j.TextUtils.getText(pkg.getMainDocumentPart().getContent().get(0)).replaceAll("\\s+", "");
		assertTrue(toc, toc.contains("1.First") && toc.contains("2.Second") && !toc.contains("3."));
	}

	@Test
	public void insertedAndDeleted() throws Exception {
		assertEquals("1. x 2. x 3. x 2. x", list("", "del", "del", ""));
		assertEquals("no tracked change", "1. x 2. x 3. x", list("", "", ""));
	}

	/** A list the paragraph has been taken out of still counts it in the original. */
	@Test
	public void aNumberTakenAway() throws Exception {
		WordprocessingMLPackage pkg = numbered("");
		String[] items = { item("", "", "a"), "<w:p" + W + "><w:pPr><w:pPrChange" + REV + "><w:pPr><w:numPr><w:ilvl w:val='0'/><w:numId w:val='1'/></w:numPr></w:pPr></w:pPrChange></w:pPr>"
				+ "<w:r><w:t>b</w:t></w:r></w:p>", item("", "del", "c"), item("", "", "d") };
		for (String i : items) pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(i));
		assertEquals("1. a\nb\n3. c\n2. d\n", Texts.plainText(pkg, TextOptions.of(TextView.MARKUP)));
	}

}
