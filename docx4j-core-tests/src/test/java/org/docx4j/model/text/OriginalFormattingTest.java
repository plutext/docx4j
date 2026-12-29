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

import org.docx4j.XmlUtils;
import org.docx4j.model.revisions.TrackedChanges;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/** Formatting changed with tracking on: each view's text is the resolved document's (WD REQ-406), with REQ-712's marks. */
public class OriginalFormattingTest {

	private static final String CHANGE = " w:id='1' w:author='A' w:date='2026-12-29T00:00:00Z'>";

	private static String run(String now, String before, String text) {
		return "<w:r><w:rPr>" + now + "<w:rPrChange" + CHANGE + "<w:rPr>" + before + "</w:rPr></w:rPrChange></w:rPr><w:t>" + text + "</w:t></w:r>"
				+ "<w:r><w:t>;</w:t></w:r>";
	}

	private static WordprocessingMLPackage document() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		String[] paragraphs = {
				run("<w:strike/>", "", "a") + run("", "<w:strike/>", "b") + run("<w:caps/>", "", "c") + run("", "<w:caps/>", "d")
						+ run("<w:vanish/>", "", "e") + run("", "<w:vanish/>", "f"),
				// a paragraph hidden, its mark too, with tracking on
				"<w:pPr><w:rPr><w:vanish/><w:rPrChange" + CHANGE + "<w:rPr/></w:rPrChange></w:rPr></w:pPr>"
						+ "<w:r><w:rPr><w:vanish/><w:rPrChange" + CHANGE + "<w:rPr/></w:rPrChange></w:rPr><w:t>g</w:t></w:r>",
				"<w:r><w:t>end</w:t></w:r>" };
		for (String p : paragraphs) {
			pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(
					"<w:p xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'>" + p + "</w:p>"));
		}
		return pkg;
	}

	@Test
	public void eachViewReadsItsOwnFormatting() throws Exception {
		WordprocessingMLPackage pkg = document();
		String before = pkg.getMainDocumentPart().getXML();
		assertEquals("a;~~b~~;c;D;e;;\ng\nend\n", Texts.plainText(pkg, TextOptions.of(TextView.ORIGINAL)));
		assertEquals("~~a~~;b;C;d;;f;\nend\n", Texts.plainText(pkg, TextOptions.of(TextView.ACCEPTED)));
		assertEquals("reading changes nothing", before, pkg.getMainDocumentPart().getXML());

		TrackedChanges.rejectAll(pkg);
		assertEquals("a;~~b~~;c;D;e;;\ng\nend\n", PlainText.of(Texts.ofResolved(pkg, TextOptions.of(TextView.ORIGINAL))));
		WordprocessingMLPackage accepted = document();
		TrackedChanges.acceptAll(accepted);
		assertEquals("~~a~~;b;C;d;;f;\nend\n", PlainText.of(Texts.ofResolved(accepted, TextOptions.of(TextView.ACCEPTED))));
	}

	/** A paragraph joined to the next, its mark deleted, is in the next one's style, so its own style's strike is gone. */
	@Test
	public void joinedTextIsInTheStyleItJoins() throws Exception {
		for (boolean resolve : new boolean[] { false, true }) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			String ns = " xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'";
			pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().add((org.docx4j.wml.Style) XmlUtils.unmarshalString(
					"<w:style" + ns + " w:type='paragraph' w:customStyle='1' w:styleId='Struck'><w:name w:val='Struck'/><w:rPr><w:strike/></w:rPr></w:style>"));
			for (String p : new String[] { "<w:pPr><w:pStyle w:val='Struck'/><w:rPr><w:del" + CHANGE.replace(">", "/>") + "</w:rPr></w:pPr><w:r><w:t>one</w:t></w:r>",
					"<w:r><w:t>two</w:t></w:r>" }) {
				pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString("<w:p" + ns + ">" + p + "</w:p>"));
			}
			if (!resolve) assertEquals("~~one~~\ntwo\n", Texts.plainText(pkg, TextOptions.of(TextView.ORIGINAL)));
			if (resolve) TrackedChanges.acceptAll(pkg);
			assertEquals("onetwo\n", Texts.plainText(pkg, TextOptions.of(TextView.ACCEPTED)));
		}
	}

	// --- the inspector (REQ-905) ------------------------------------------------------------------------

	private static InspectFinding finding(WordprocessingMLPackage pkg, String kind, String excerpt) {
		for (InspectFinding f : Inspect.of(pkg).findings()) if (f.getKind().equals(kind) && f.getExcerpt().equals(excerpt)) return f;
		return null;
	}

	/** Its group in the accepted, the original and the markup view, as plain text. */
	private static String groups(InspectFinding f, Inspection.Format format) {
		StringBuilder sb = new StringBuilder();
		for (TextView v : TextView.values()) sb.append(f.group(TextOptions.of(v), format, null)).append(' ');
		return sb.toString().trim().toLowerCase();
	}

	private static WordprocessingMLPackage of(String... paragraphs) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		for (String p : paragraphs) pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(
				"<w:p xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'>" + p + "</w:p>"));
		return pkg;
	}

	/** Text hidden with tracking on is in the original view, so it is unseen there, not omitted; the finding stays. */
	@Test
	public void hiddenIsJudgedByTheView() throws Exception {
		WordprocessingMLPackage pkg = of(run("<w:vanish/>", "", "now") + run("", "<w:vanish/>", "before") + "<w:r><w:rPr><w:vanish/></w:rPr><w:t>always</w:t></w:r>"
				+ run("<w:sz w:val='2'/>", "<w:sz w:val='2'/><w:vanish/>", "tiny"));
		InspectFinding now = finding(pkg, InspectFinding.TEXT_HIDDEN, "now");
		assertEquals("omitted unseen omitted", groups(now, Inspection.Format.PLAIN));
		assertEquals(java.util.Collections.singletonList("hidden: true"), now.getReveal().getOptions());
		assertEquals("omitted omitted omitted", groups(finding(pkg, InspectFinding.TEXT_HIDDEN, "always"), Inspection.Format.PLAIN));
		assertEquals("no longer hidden", null, finding(pkg, InspectFinding.TEXT_HIDDEN, "before"));
		// another finding in text the original view leaves out
		InspectFinding tiny = finding(pkg, InspectFinding.TEXT_TINY, "tiny");
		assertEquals("unseen omitted unseen", groups(tiny, Inspection.Format.PLAIN));
		assertEquals(java.util.Collections.emptyList(), tiny.getReveal().getOptions());
		for (TextView v : TextView.values()) {
			assertEquals(v.toString(), now.isIn(TextOptions.of(v), Inspection.Format.PLAIN, null), Texts.plainText(pkg, TextOptions.of(v)).contains("now"));
			assertEquals(v.toString(), tiny.isIn(TextOptions.of(v), Inspection.Format.PLAIN, null), Texts.plainText(pkg, TextOptions.of(v)).contains("tiny"));
		}
	}

	/** Text joined to the next paragraph has that one's style: hidden by its own, it is in the accepted view. */
	@Test
	public void joinedTextIsJudgedByTheStyleItJoins() throws Exception {
		WordprocessingMLPackage pkg = of("<w:pPr><w:pStyle w:val='Secret'/><w:rPr><w:del" + CHANGE.replace(">", "/>") + "</w:rPr></w:pPr><w:r><w:t>one</w:t></w:r>",
				"<w:r><w:t>two</w:t></w:r>");
		pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().add((org.docx4j.wml.Style) XmlUtils.unmarshalString(
				"<w:style xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main' w:type='paragraph' w:customStyle='1' w:styleId='Secret'>"
				+ "<w:name w:val='Secret'/><w:rPr><w:vanish/></w:rPr></w:style>"));
		InspectFinding f = null;
		for (InspectFinding x : Inspect.of(pkg).findings()) if (x.getExcerpt().equals("one")) f = x;
		for (TextView v : TextView.values()) {
			assertEquals(v.toString(), f.isIn(TextOptions.of(v), Inspection.Format.PLAIN, null), Texts.plainText(pkg, TextOptions.of(v)).contains("one"));
		}
		assertEquals("unseen omitted omitted", groups(f, Inspection.Format.PLAIN));
	}

	/** A number struck in part with tracking on: the original view has no mark to show the parts apart. */
	@Test
	public void aJoinIsJudgedByTheViewsMarks() throws Exception {
		WordprocessingMLPackage pkg = of("<w:r><w:rPr><w:strike/><w:rPrChange" + CHANGE + "<w:rPr/></w:rPrChange></w:rPr><w:t>1.316</w:t></w:r><w:r><w:t>1.335</w:t></w:r>");
		InspectFinding f = finding(pkg, InspectFinding.TEXT_FORMATTING_JOIN, "1.3161.335");
		assertEquals("info unseen info", groups(f, Inspection.Format.PLAIN));
		assertEquals("info unseen info", groups(f, Inspection.Format.MARKDOWN));
	}

	/** A note whose reference was hidden with tracking on is reached in the original view. */
	@Test
	public void aNoteOfAHiddenReference() throws Exception {
		WordprocessingMLPackage pkg = of("<w:r><w:t>body</w:t></w:r><w:r><w:rPr><w:vanish/><w:rPrChange" + CHANGE + "<w:rPr/></w:rPrChange></w:rPr><w:footnoteReference w:id='2'/></w:r>");
		org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart notes = new org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart();
		notes.setJaxbElement((org.docx4j.wml.CTFootnotes) XmlUtils.unmarshalString("<w:footnotes xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'>"
				+ "<w:footnote w:id='2'><w:p><w:r><w:rPr><w:sz w:val='2'/></w:rPr><w:t>note</w:t></w:r></w:p></w:footnote></w:footnotes>",
				org.docx4j.jaxb.Context.jc, org.docx4j.wml.CTFootnotes.class));
		pkg.getMainDocumentPart().addTargetPart(notes);
		InspectFinding f = finding(pkg, InspectFinding.TEXT_TINY, "note");
		for (TextView v : TextView.values()) {
			assertEquals(v.toString(), f.isIn(TextOptions.of(v), Inspection.Format.PLAIN, null), Texts.plainText(pkg, TextOptions.of(v)).contains("note"));
		}
		assertEquals("omitted unseen omitted", groups(f, Inspection.Format.PLAIN));
	}

	/** A hidden paragraph of inserted text isn't in the original view at all, whatever hides it. */
	@Test
	public void aHiddenParagraphOfInsertedText() throws Exception {
		String hidden = "<w:rPr><w:vanish/><w:rPrChange" + CHANGE + "<w:rPr/></w:rPrChange></w:rPr>";
		WordprocessingMLPackage pkg = of("<w:pPr>" + hidden + "</w:pPr><w:ins" + CHANGE + "<w:r>" + hidden + "<w:t>secret</w:t></w:r></w:ins>", "<w:r><w:t>end</w:t></w:r>");
		InspectFinding f = finding(pkg, InspectFinding.PARAGRAPH_HIDDEN, "secret");
		assertEquals("omitted omitted omitted", groups(f, Inspection.Format.PLAIN));
		for (TextView v : TextView.values()) {
			assertEquals(v.toString(), f.isIn(TextOptions.of(v), Inspection.Format.PLAIN, null), Texts.plainText(pkg, TextOptions.of(v)).contains("secret"));
		}
	}

	/** With no styles part, the run's recorded formatting is still what the original view reads. */
	@Test
	public void withNoStylesPart() throws Exception {
		WordprocessingMLPackage pkg = of(run("<w:vanish/>", "", "now"));
		org.docx4j.openpackaging.parts.relationships.RelationshipsPart rels = pkg.getMainDocumentPart().getRelationshipsPart();
		rels.removePart(pkg.getMainDocumentPart().getStyleDefinitionsPart().getPartName());
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		pkg.save(out);
		pkg = WordprocessingMLPackage.load(new java.io.ByteArrayInputStream(out.toByteArray()));
		assertEquals(null, pkg.getMainDocumentPart().getStyleDefinitionsPart());
		assertEquals("omitted unseen omitted", groups(finding(pkg, InspectFinding.TEXT_HIDDEN, "now"), Inspection.Format.PLAIN));
	}
}
