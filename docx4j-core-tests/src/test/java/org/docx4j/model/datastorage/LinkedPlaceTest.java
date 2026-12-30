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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.Arrays;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.model.text.Inspect;
import org.docx4j.model.text.InspectFinding;
import org.docx4j.model.text.TextBlock;
import org.docx4j.model.text.TextCell;
import org.docx4j.model.text.TextOptions;
import org.docx4j.model.text.TextResult;
import org.docx4j.model.text.TextRow;
import org.docx4j.model.text.TextWarning;
import org.docx4j.model.text.Texts;
import org.docx4j.openpackaging.io3.LoadOptions;
import org.docx4j.openpackaging.io3.RepairMode;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.Test;

/**
 * Controls linked to one value and round more than one value's place, a larger table or other controls among them: left as
 * they are, the controls inside them bound; or, where the package is loaded with repair: word, read and bound as Word's repair
 * leaves them (CR-106, CR-072). What the text model reads before binding is what the bound document holds. The files are
 * inputs of docx4j-python's Word rounds cr049-w0, cr049-w2 and cr014-nc, and docx4j-core-ts's core-ts-bound-kinds; what is
 * expected with repair: word is the text of the document Word saved.
 */
public class LinkedPlaceTest {

	private static final String IMPLEMENTATION = "docx4j.model.datastorage.BindingHandler.Implementation";
	private static final String[] BINDERS = { "BindingTraverserXSLT", "BindingTraverserNonXSLT", "BindingTraverserStAX" };
	private static final File FILES = new File(System.getProperty("user.dir") + "/src/test/resources/OpenDoPE/linked-place");

	/** The file, what is read by default (null where that is the same), and what Word leaves, both without the paragraphs round it. */
	private static final String[][] EXPECTED = {
			{ "tbl", "[OLD1,OLD2]/[OLD3,OLD4]", "[NEWVALUE]" },
			{ "tbl-rich", "[OLD1,OLD2]/[OLD3,OLD4]", "[NEWVALUE]" },
			{ "tbl-first", "[NEWVALUE,KEEP2]/[KEEP3,KEEP4]", "[NEWVALUE]" },
			{ "tbl-merged", "[OLD1]/[OLD3,OLD4]", "[NEWVALUE]" },
			{ "tbl-para", "[OLD1,OLD2]/[OLD3,OLD4]/OLD5", "NEWVALUE" },
			{ "para-tbl-one", "OLD1/[OLD2]", "[NEWVALUE]" },
			{ "tbl-one-para", "[OLD1]/OLD2", "NEWVALUE" },
			{ "tc-nested", "[HEADA,HEADB]/[OLD1OLD2,RIGHT]/[LASTA,LASTB]", "[HEADA,HEADB]/[NEWVALUE,RIGHT]/[LASTA,LASTB]" },
			// linked by w15:dataBinding, with no type
			{ "w15r-row", "[HEADA,HEADB]/[OLD1,OLD2]/[LASTA,LASTB]", "[HEADA,HEADB]/[NEWVALUE]/[LASTA,LASTB]" },
			{ "w15r-cells", "[HEADA,HEADB]/[OLD1,OLD2]/[LASTA,LASTB]", "[HEADA,HEADB]/[NEWVALUE]/[LASTA,LASTB]" },
			{ "w15r-tbl", "[OLD1,OLD2]/[OLD3,OLD4]", "[NEWVALUE]" },
			{ "w15r-block", "INNERNEW", "OUTERNEW" },
			{ "tbl-one-old", null, "[NEWVALUE]" },
			{ "block-one-w15", null, "NEWVALUE" },
			{ "tc-two-w15", null, "[HEADA,HEADB]/[NEWVALUE,RIGHT]/[LASTA,LASTB]" },
			{ "nested-block-none", null, "INNERNEW" },
			{ "nested-block-text", null, "INNERNEW" },
			{ "nested-para-none", "OUTPRE INNERNEW OUTPOST", "OUTERNEW" },
			{ "nested-para-text", "OUTPRE INNERNEW OUTPOST", "OUTERNEW" },
			{ "nested-para-rich", "OUTPRE INNERNEW OUTPOST", "OUTERNEW" },
			{ "nested-paras-none", "INNERNEW/SECONDNEW", "OUTERNEW" },
			{ "nested-inner-unbound", "OUTPRE INNEROLD OUTPOST", "OUTERNEW" },
			{ "nested-run-none", "Start OUTPRE INNERNEW OUTPOST end", "Start OUTERNEW end" },
			{ "nested-run-text", "Start OUTPRE INNERNEW OUTPOST end", "Start OUTERNEW end" },
			{ "nested-run-rich", "Start OUTPRE INNERNEW OUTPOST end", "Start OUTERNEW end" },
			{ "nested-cell-none", "[HEADA,HEADB]/[OUTPRE INNERNEW OUTPOST,RIGHT]/[LASTA,LASTB]", "[HEADA,HEADB]/[OUTERNEW,RIGHT]/[LASTA,LASTB]" },
			{ "nested-row-text", "[HEADA,HEADB]/[LAB1,INNERNEW]/[LASTA,LASTB]", "[HEADA,HEADB]/[OUTERNEW]/[LASTA,LASTB]" },
			{ "nested-tbl-none", "[LAB1,INNERNEW]/[LAB2,SECONDNEW]", "[OUTERNEW]" },
			{ "nested-tbl-text", "[LAB1,INNERNEW]/[LAB2,SECONDNEW]", "[OUTERNEW]" },
			{ "nested-tbl-one", "[OUTPRE INNERNEW OUTPOST]", "[OUTERNEW]" },
			// the outer's text is its value already; and the outer is linked to the element holding the inner ones' nodes
			{ "nested-same-para", null, "OUTPRE INNERNEW OUTPOST" },
			{ "nested-parent-para", null, "OUTPRE INNERNEW OUTPOST" },
			{ "nested-unbound-none-para", null, "OUTPRE INNERNEW OUTPOST" },
	};

	private static WordprocessingMLPackage load(File file, RepairMode mode) throws Exception {
		return WordprocessingMLPackage.load(file, new LoadOptions().repairMode(mode));
	}

	private static WordprocessingMLPackage bound(WordprocessingMLPackage pkg, String binder) throws Exception {
		String before = Docx4jProperties.getProperty(IMPLEMENTATION, "BindingTraverserNonXSLT");
		Docx4jProperties.setProperty(IMPLEMENTATION, binder);
		try {
			Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
		} finally {
			Docx4jProperties.setProperty(IMPLEMENTATION, before);
		}
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(bos.toByteArray()));
	}

	/** Paragraphs and rows, a slash between them; a row's cells in brackets. */
	private static String text(TextResult result) {
		StringBuilder sb = new StringBuilder();
		for (TextBlock block : result.blocks()) {
			if (block.getKind() != TextBlock.Kind.TABLE) sb.append(block.getText()).append('/');
			for (TextRow row : block.getRows()) {
				sb.append('[');
				for (TextCell cell : row.getCells()) {
					if (cell != row.getCells().get(0)) sb.append(',');
					for (TextBlock b : cell.getBlocks()) sb.append(b.getText());
				}
				sb.append("]/");
			}
		}
		return sb.toString();
	}

	private static String stored(WordprocessingMLPackage pkg) throws Exception {
		return text(Texts.of(pkg, new TextOptions().bindings(TextOptions.Bindings.SURFACE)));
	}

	private static String between(String name, String text) {
		String before = "Before " + name.replace("nested-", "").replaceFirst("^(para-tbl-one|tbl-one-para|w15r-.*)$", "new-$1") + "./";
		assertTrue(name + ": " + text, text.startsWith(before) && text.endsWith("/After./"));
		return text.substring(before.length(), text.length() - "/After./".length());
	}

	@Test
	public void readAndBoundAlike() throws Exception {
		for (String[] e : EXPECTED) {
			File file = new File(FILES, e[0] + ".docx");
			String asStored = e[1] == null ? e[2] : e[1];
			for (RepairMode mode : RepairMode.values()) {
				String expected = mode == RepairMode.WORD ? e[2] : asStored;
				String read = text(Texts.of(load(file, mode), new TextOptions()));
				assertEquals(e[0] + ", read, " + mode, expected, between(e[0], read));
				for (String binder : BINDERS) assertEquals(e[0] + ", " + binder + ", " + mode, read, stored(bound(load(file, mode), binder)));
			}
		}
	}

	/** Every file, whatever it holds, binds and is read alike. */
	@Test
	public void noFileFails() throws Exception {
		File[] files = FILES.listFiles((dir, name) -> name.endsWith(".docx"));
		Arrays.sort(files);
		assertTrue(String.valueOf(files.length), files.length > 25);
		for (File file : files) {
			for (String binder : BINDERS) {
				assertEquals(file.getName() + ", " + binder, text(Texts.of(load(file, RepairMode.NONE), new TextOptions())), stored(bound(load(file, RepairMode.NONE), binder)));
			}
		}
	}

	@Test
	public void theOuterIsFlagged() throws Exception {
		for (String name : new String[] { "tbl", "nested-para-none", "nested-cell-none", "nested-tbl-text", "nested-block-none" }) {
			int differs = 0;
			for (TextWarning w : Texts.of(load(new File(FILES, name + ".docx"), RepairMode.NONE), new TextOptions()).warnings()) {
				if (TextWarning.SDT_BINDING_DIFFERS.equals(w.getKind())) differs++;
			}
			assertTrue(name + ": " + differs, differs >= 1);
		}
	}

	/** After repair: word a row's control is round the one cell left, so that Word needn't repair the file again. */
	@Test
	public void whatARepairedRowIsSavedAs() throws Exception {
		for (String binder : BINDERS) {
			WordprocessingMLPackage pkg = bound(load(new File(FILES, "nested-row-text.docx"), RepairMode.WORD), binder);
			String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false).replaceAll(">\\s+<", "><");
			assertTrue(binder + ": " + xml, xml.contains("<w:tr><w:sdt>") || xml.matches("(?s).*<w:tr [^>]*><w:sdt>.*"));
			assertFalse(binder + ": " + xml, xml.contains("LAB1"));
		}
	}

	/** A linked control which holds a condition kept is filled: the condition states structure, and isn't content of its own. */
	@Test
	public void openDoPEStructureDoesNotCount() throws Exception {
		for (String[] shape : new String[][] { { "od:rptd=x", "OUTERNEW" }, { "some=tag", "OUTPRE INNERNEW OUTPOST" }, { null, "OUTPRE INNERNEW OUTPOST" } }) {
			for (String binder : BINDERS) {
				WordprocessingMLPackage pkg = load(new File(FILES, "nested-para-text.docx"), RepairMode.NONE);
				String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
				int inner = xml.indexOf("<w:sdtPr>", xml.indexOf("<w:sdtPr>") + 1) + "<w:sdtPr>".length();
				if (shape[0] != null) {
					xml = xml.substring(0, inner) + "<w:tag w:val=\"" + shape[0] + "\"/>" + xml.substring(inner).replaceFirst("<w:tag w:val=\"[^\"]*\"/>", "");
				}
				pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(xml));
				assertEquals(shape[0] + ", " + binder, shape[1], between("nested-para-text", stored(bound(pkg, binder))));
			}
		}
	}

	/** The inspector says the outer's stored text is unseen just where the outer's value is what is read. */
	@Test
	public void theInspector() throws Exception {
		for (String[] e : EXPECTED) {
			if (!e[0].startsWith("nested-") && !e[0].startsWith("w15r-") || e[0].equals("nested-unbound-none-para")) continue;
			for (RepairMode mode : RepairMode.values()) {
				WordprocessingMLPackage pkg = load(new File(FILES, e[0] + ".docx"), mode);
				boolean outerRead = text(Texts.of(load(new File(FILES, e[0] + ".docx"), mode), new TextOptions())).matches(".*(OUTERNEW|NEWVALUE).*");
				boolean outerFlagged = false;
				for (InspectFinding f : Inspect.of(pkg).findings()) {
					// an inner control's own stored text, INNEROLD or SECONDOLD alone, is another finding
					if (InspectFinding.SDT_STORED_SURFACE.equals(f.getKind())) outerFlagged |= !f.getExcerpt().matches("INNEROLD|SECONDOLD") || e[0].equals("w15r-block") && mode == RepairMode.WORD;
				}
				assertEquals(e[0] + ", " + mode, outerRead, outerFlagged);
			}
		}
		// an untyped w15:dataBinding round nothing but a control which states OpenDoPE structure
		WordprocessingMLPackage pkg = load(new File(FILES, "w15r-block.docx"), RepairMode.NONE);
		String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
		int inner = xml.indexOf("<w:sdtPr>", xml.indexOf("<w:sdtPr>") + 1), end = xml.indexOf("</w:sdtPr>", inner);
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(xml.substring(0, inner) + "<w:sdtPr><w:tag w:val=\"od:condition=c\"/>" + xml.substring(end)));
		assertTrue(text(Texts.of(pkg, new TextOptions())).contains("INNEROLD"));
		for (InspectFinding f : Inspect.of(pkg).findings()) assertFalse(f.toString(), InspectFinding.SDT_STORED_SURFACE.equals(f.getKind()));
	}

	/** A cell holding a table keeps it. */
	@Test
	public void aNestedTableIsKept() throws Exception {
		for (String binder : BINDERS) {
			String xml = XmlUtils.marshaltoString(bound(load(new File(FILES, "tc-nested.docx"), RepairMode.NONE), binder).getMainDocumentPart().getJaxbElement(), true, false);
			assertTrue(binder, xml.contains(">OLD1<") && xml.contains(">OLD2<") && !xml.contains(">NEWVALUE<"));
		}
	}

	/** A table in a text box in the paragraph isn't one the control stands round: the paragraph is one value's place. */
	@Test
	public void aTableInATextBox() throws Exception {
		String box = "<w:r><w:pict><v:shape xmlns:v=\"urn:schemas-microsoft-com:vml\" style=\"width:100pt;height:50pt\"><v:textbox><w:txbxContent>"
				+ "<w:tbl><w:tblPr/><w:tblGrid><w:gridCol w:w=\"900\"/><w:gridCol w:w=\"900\"/></w:tblGrid><w:tr><w:tc><w:p/></w:tc><w:tc><w:p/></w:tc></w:tr></w:tbl><w:p/>"
				+ "</w:txbxContent></v:textbox></v:shape></w:pict></w:r>";
		for (String binder : BINDERS) {
			WordprocessingMLPackage pkg = load(new File(FILES, "block-one-w15.docx"), RepairMode.NONE);
			String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
			int run = xml.indexOf("<w:r>", xml.indexOf("<w:sdtContent>"));
			pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(xml.substring(0, run) + box + xml.substring(run)));
			assertTrue(binder, stored(bound(pkg, binder)).contains("NEWVALUE"));
		}
	}

	/** Half a bookmark, or of a comment range, beside a linked control's paragraph, its other half outside: the default binder and StAX keep it, as 17.3.9 did. */
	@Test
	public void aBookmarkEndingBesideTheParagraph() throws Exception {
		for (String binder : new String[] { "BindingTraverserNonXSLT", "BindingTraverserStAX" }) {
			WordprocessingMLPackage pkg = load(new File(FILES, "block-one-w15.docx"), RepairMode.NONE);
			String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
			xml = xml.replaceFirst("<w:body>", "<w:body><w:bookmarkStart w:id=\"77\" w:name=\"b\"/>").replaceFirst("</w:sdtContent>", "<w:bookmarkEnd w:id=\"77\"/><w:commentRangeEnd w:id=\"3\"/></w:sdtContent>");
			pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(xml));
			WordprocessingMLPackage bound = bound(pkg, binder);
			assertTrue(binder, stored(bound).contains("NEWVALUE"));
			xml = XmlUtils.marshaltoString(bound.getMainDocumentPart().getJaxbElement(), true, false);
			assertTrue(binder, xml.contains("<w:bookmarkEnd w:id=\"77\"") && xml.contains("<w:commentRangeEnd w:id=\"3\""));
		}
	}

	/** A bookmark before a linked control's first paragraph: until 17.3.10 the default binder and StAX failed for the whole document. */
	@Test
	public void aBookmarkFirst() throws Exception {
		for (String name : new String[] { "block-one-w15", "tbl-one-old" }) {
			for (String binder : BINDERS) {
				WordprocessingMLPackage pkg = load(new File(FILES, name + ".docx"), RepairMode.NONE);
				String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
				pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(xml.replaceFirst("<w:sdtContent>",
						"<w:sdtContent><w:bookmarkStart w:id=\"77\" w:name=\"b\"/><w:bookmarkEnd w:id=\"77\"/>")));
				assertTrue(name + ", " + binder, stored(bound(pkg, binder)).contains("NEWVALUE"));
			}
		}
	}
}
