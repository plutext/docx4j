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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.ResourceUtils;
import org.junit.Test;

/**
 * List labels (REQ-510) and struck text's {@code ~~} (REQ-712), both written in plain text by default since 17.3.10.
 * The document has a list for each kind of bullet, a numbered heading, and text struck by its run and by its style.
 */
public class ListLabelsAndStruckTest {

	private static String text(TextOptions options) throws Exception {
		return Texts.plainText(WordprocessingMLPackage.load(ResourceUtils.getResource("text-labels-and-struck.docx")), options);
	}

	private static final String LABELS = "\u2022\tSymbol item\n" // U+F0B7 in Symbol
			+ "\u2013\tArial item\n" // a dash is ordinary text
			+ "\u2610\tMS Gothic item\n" // so is a box
			+ "\u2022\tCourier New item\n" // Word's second-level o
			+ "o\tArial item\n" // an o in any other font
			+ "\u2022\tWingdings item\n" // n in Wingdings
			+ "Arial item\n" // a level with no text
			+ "1.2 Payment\n"; // its w:suff is a space

	@Test
	public void byDefault() throws Exception {
		assertEquals(LABELS
				+ "~~1.316~~1.335\n"
				+ "a ~~one two~~  b\n" // one pair, whatever else differs, white space outside
				+ "~~up~~\n~~down~~\n" // a pair a line
				+ "~~styled,~~ not this ~~but this~~\n" // by the paragraph's style
				+ "~~by hand~~ ~~new~~\n"
				+ "   \n"
				+ "~~483~~\n", text(new TextOptions()));
	}

	/** The marks inside a revision's, the label outside */
	@Test
	public void inMarkup() throws Exception {
		assertTrue(text(new TextOptions().view(TextView.MARKUP)).contains("\n~~by hand~~ {--~~both~~tracked--}{++~~new~~++}\n"));
	}

	/** The text as until 17.3.10 */
	@Test
	public void bothOff() throws Exception {
		String old = text(new TextOptions().listLabels(false).struck(TextOptions.Struck.ASIS));
		assertTrue(old, old.startsWith("Symbol item\nArial item\n"));
		assertTrue(old, old.contains("\nPayment\n1.3161.335\na one two  b\nup\ndown\nstyled, not this but this\nby hand new\n"));
		assertFalse(old.contains("~~"));
	}

	@Test
	public void byName() {
		assertEquals("asis", TextOptions.of(java.util.Collections.singletonMap("struck", "asis")).toMap().get("struck"));
		assertEquals("mark", new TextOptions().toMap().get("struck"));
		assertEquals("Word's own text has no mark", TextOptions.Struck.ASIS, new TextOptions().profile(TextOptions.Profile.WORD_TEXT).getStruck());
	}

	/** Neither is in a block's text, which is what a reader finds and compares by */
	@Test
	public void notInTheBlockModel() throws Exception {
		TextResult result = Texts.of(WordprocessingMLPackage.load(ResourceUtils.getResource("text-labels-and-struck.docx")), new TextOptions());
		TextBlock first = result.blocks().get(0), figures = null;
		assertEquals("Symbol item", first.getText());
		assertEquals("\u2022\t", first.getListLabel());
		for (TextBlock b : result.blocks()) if (b.getText().startsWith("1.316")) figures = b;
		assertEquals("1.3161.335", figures.getText());
		assertTrue(figures.getRuns().get(0).isStruck());
		assertFalse(figures.getRuns().get(1).isStruck());
	}
}
