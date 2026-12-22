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
package org.docx4j.model.revisions;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.P;
import org.junit.Test;

/**
 * An emoji in a tracked change: Word writes it as {@code mc:AlternateContent} in the run, a
 * {@code w16se:symEx} in its {@code mc:Choice Requires="w16se"} and the character as text in its
 * {@code mc:Fallback} (bridge set symex1, 2026-11-28; Word reads the Choice). The change's text is the
 * emoji: until 17.3.10 it was empty, the run's item being no text the tracked changes knew
 * (docx4j-python's finding, 2026-12-22).
 */
public class TrackedChangesEmojiTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\" "
			+ "xmlns:w16se=\"http://schemas.microsoft.com/office/word/2015/wordml/symex\"";
	private static final String D = " w:date=\"2026-12-22T00:00:00Z\"";
	private static final String FONTS = "<w:rFonts w:ascii=\"Segoe UI Emoji\" w:eastAsia=\"Segoe UI Emoji\" w:hAnsi=\"Segoe UI Emoji\" w:cs=\"Segoe UI Emoji\"/>";
	/** Word's own run properties on an emoji run (symex1, s03's save). */
	private static final String RPR = "<w:rPr><mc:AlternateContent><mc:Choice Requires=\"w16se\">" + FONTS
			+ "</mc:Choice><mc:Fallback>" + FONTS + "</mc:Fallback></mc:AlternateContent></w:rPr>";
	private static final String EMOJI = "😀";

	/** Word's emoji run (symex1, s03's save): a w16se:symEx for each code, and a Fallback of {@code fallbackTag} holding {@code fallback}. */
	private static String emoji(String codes, String fallbackTag, String fallback) {
		StringBuilder choice = new StringBuilder();
		for (String code : codes.split(" ")) choice.append("<w16se:symEx w16se:font=\"Segoe UI Emoji\" w16se:char=\"").append(code).append("\"/>");
		return "<w:r>" + RPR + "<mc:AlternateContent><mc:Choice Requires=\"w16se\">" + choice + "</mc:Choice><mc:Fallback><w:"
				+ fallbackTag + ">" + fallback + "</w:" + fallbackTag + "></mc:Fallback></mc:AlternateContent></w:r>";
	}

	private static String emoji() {
		return emoji("1F600", "t", EMOJI);
	}

	private static String wrap(String kind, int id, String author, String body) {
		return "<w:" + kind + " w:id=\"" + id + "\" w:author=\"" + author + "\"" + D + ">" + body + "</w:" + kind + ">";
	}

	private static String run(String t) {
		return "<w:r><w:t xml:space=\"preserve\">" + t + "</w:t></w:r>";
	}

	private static WordprocessingMLPackage pkg(String... paragraphContent) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		for (String body : paragraphContent) {
			String p = "<w:p " + NS + ">" + run("[") + body + run("]") + "</w:p>";
			pkg.getMainDocumentPart().getContent().add((P) XmlUtils.unmarshalString(p, Context.jc, P.class));
		}
		return pkg;
	}

	private static List<String> texts(WordprocessingMLPackage pkg) {
		List<String> out = new ArrayList<String>();
		for (TrackedChange change : TrackedChanges.in(pkg)) out.add(change.getType() + " " + change.getText());
		return out;
	}

	@Test
	public void insertedEmojiIsItsText() throws Exception {
		WordprocessingMLPackage pkg = pkg(wrap("ins", 1, "Probe B", emoji()));
		assertEquals("[ADDED " + EMOJI + "]", texts(pkg).toString());
		// two in one Choice, in order (symex1's measure of the text model)
		pkg = pkg(wrap("ins", 1, "Probe B", emoji("1F44D 1F3FD", "t", "👍🏽")));
		assertEquals("[ADDED 👍🏽]", texts(pkg).toString());
	}

	@Test
	public void deletedEmojiIsItsText() throws Exception {
		// the Fallback as w:t (what docx4j's and docx4j-python's deleters leave) or as w:delText
		WordprocessingMLPackage pkg = pkg(wrap("del", 1, "Probe A", emoji("1F600", "t", EMOJI)),
				wrap("del", 2, "Probe A", emoji("1F600", "delText", EMOJI)));
		assertEquals("[DELETED " + EMOJI + ", DELETED " + EMOJI + "]", texts(pkg).toString());
	}

	@Test
	public void theChoiceIsRead() throws Exception {
		// as Word reads it (symex1): a Fallback holding other text is not the change's text
		WordprocessingMLPackage pkg = pkg(wrap("del", 1, "Probe A", emoji("1F600", "t", "#")));
		assertEquals("[DELETED " + EMOJI + "]", texts(pkg).toString());
	}

	@Test
	public void symExInTheRunItself() throws Exception {
		// one a program built: w16se:symEx a run's own child, no mc:AlternateContent
		String run = "<w:r><w16se:symEx w16se:font=\"Segoe UI Emoji\" w16se:char=\"1f600\"/></w:r>";
		WordprocessingMLPackage pkg = pkg(wrap("ins", 1, "Probe B", run));
		assertEquals("[ADDED " + EMOJI + "]", texts(pkg).toString());
	}

	@Test
	public void movedEmojiIsItsText() throws Exception {
		String from = "<w:moveFromRangeStart w:id=\"1\" w:author=\"Probe A\"" + D + " w:name=\"move1\"/>"
				+ wrap("moveFrom", 2, "Probe A", emoji()) + "<w:moveFromRangeEnd w:id=\"1\"/>";
		String to = "<w:moveToRangeStart w:id=\"3\" w:author=\"Probe A\"" + D + " w:name=\"move1\"/>"
				+ wrap("moveTo", 4, "Probe A", emoji()) + "<w:moveToRangeEnd w:id=\"3\"/>";
		for (TrackedChange change : TrackedChanges.in(pkg(from, to))) assertEquals(change.toString(), EMOJI, change.getText());
		assertEquals(2, TrackedChanges.in(pkg(from, to)).size());
	}

	@Test
	public void anUntrackedEmojiSeparatesChanges() throws Exception {
		// text between two insertions keeps them two changes; until 17.3.10 an emoji was no text, and they were one
		WordprocessingMLPackage pkg = pkg(wrap("ins", 1, "Probe B", run("a")) + emoji() + wrap("ins", 2, "Probe B", run("b")));
		assertEquals("[ADDED a, ADDED b]", texts(pkg).toString());
	}

}
