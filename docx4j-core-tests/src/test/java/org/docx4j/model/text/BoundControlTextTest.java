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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.customXmlProperties.DatastoreItem;
import org.docx4j.model.datastorage.CustomXmlDataStorage;
import org.docx4j.model.datastorage.CustomXmlDataStorageImpl;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePropertiesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.junit.Test;
import org.xml.sax.InputSource;

/**
 * Bound content controls read as Word shows them (CR-072, WD REQ-509). The fixtures in OpenDoPE are docx4j-portfolio's
 * probes and docx4j's bind-rich-explicit; what each control should read is Word 365's own reading of it.
 */
public class BoundControlTextTest {

	private static final String ITEM_ID = "{5B2D8E10-3C4F-4A61-9D27-0F1E2D3C4B5A}";
	private static final String NS = " xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'"
			+ " xmlns:w14='http://schemas.microsoft.com/office/word/2010/wordml' xmlns:w15='http://schemas.microsoft.com/office/word/2012/wordml'";

	private static WordprocessingMLPackage fixture(String name) throws Exception {
		return WordprocessingMLPackage.load(new File(System.getProperty("user.dir") + "/src/test/resources/OpenDoPE/" + name));
	}

	private static String text(WordprocessingMLPackage pkg) throws Exception {
		return Texts.plainText(pkg, new TextOptions());
	}

	private static TextOptions surface() {
		return new TextOptions().bindings(TextOptions.Bindings.SURFACE);
	}

	private static void has(String text, String... expected) {
		for (String s : expected) assertTrue(s + " in " + text, text.contains(s));
	}

	private static List<String> stored(WordprocessingMLPackage pkg) {
		List<String> out = new ArrayList<String>();
		for (InspectFinding f : Inspect.of(pkg).findings()) if (InspectFinding.SDT_STORED_SURFACE.equals(f.getKind())) out.add(f.getExcerpt());
		return out;
	}

	@Test
	public void typedControls() throws Exception {
		String text = text(fixture("typed-controls.docx"));
		has(text, "22 October 2026 (end)", "DD2_SECOND_ITEM (end)", "CB3_XML_FREE_TEXT (end)", "☒ (end)");
		assertFalse(text, text.contains("DD2_FIRST_ITEM") || text.contains("CB3_FIRST_ITEM") || text.contains("☐"));
		String stored = Texts.plainText(fixture("typed-controls.docx"), surface());
		has(stored, "1 January 2001 (end)", "DD2_FIRST_ITEM (end)", "CB3_FIRST_ITEM (end)", "☐ (end)");
	}

	/** Once bound, the document shows its values, so nothing differs and the inspector has nothing to say. */
	@Test
	public void aControlShowingItsValueIsNotFlagged() throws Exception {
		assertEquals(4, stored(fixture("typed-controls.docx")).size());
		WordprocessingMLPackage pkg = fixture("typed-controls.docx");
		Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
		assertEquals(new ArrayList<String>(), stored(pkg));
		for (TextWarning w : Texts.of(pkg, new TextOptions()).warnings()) assertFalse(w.toString(), TextWarning.SDT_BINDING_DIFFERS.equals(w.getKind()));
	}

	/** Dates, by format and language, a value that is no date among them; the time as stored (CR-072 D1). */
	@Test
	public void dates() throws Exception {
		String text = text(fixture("typed-controls-dates.docx"));
		has(text, "3:05 PM (end)", "15:05 (end)", "22 Oktober 2026 (end)", "Thursday, 22 October 2026 (end)", "not-a-date (end)", "2026-13-45 (end)");
	}

	/** Word binds a control with no type, or an explicit w:richText, as plain text; a combo box shows its item's text. */
	@Test
	public void richTextControls() throws Exception {
		String text = text(fixture("bind-rich-explicit.docx"));
		has(text, "RX1_XML_VALUE", "RX2_XML_VALUE", "RX3_XML_VALUE", "CB4_SECOND_ITEM", "CB5_SECOND_ITEM");
		assertFalse(text, text.contains("STALE_SURFACE"));
		has(text(fixture("bind-plain.docx")), "B10_XML_VALUE");
		// escaped Flat OPC is shown as its characters
		text = text(fixture("bind-rich-flatopc.docx"));
		has(text, "pkg:package", "RT1_FLATOPC_VALUE");
		assertFalse(text, text.contains("RT1_STALE_SURFACE"));
	}

	@Test
	public void repeatingSections() throws Exception {
		has(text(fixture("w15-repeating-section-three-items.docx")), "\nItem: RS_ITEM_A\nItem: RS_ITEM_B\nItem: RS_ITEM_C\nEND_OF_BODY\n");
		has(Texts.plainText(fixture("w15-repeating-section-three-items.docx"), surface()), "\nItem: RS_ITEM_STALE\nEND_OF_BODY\n");
		has(text(fixture("w15-repeating-section-zero-items.docx")), "RS0_ITEM_STALE");
	}

	/** What the generator makes of the same document, read with no binding, is what the text model reads in the template. */
	@Test
	public void theGeneratorAgrees() throws Exception {
		for (String name : new String[] { "typed-controls.docx", "typed-controls-dates.docx", "w15-repeating-section-three-items.docx", "w15-repeating-section-zero-items.docx" }) {
			WordprocessingMLPackage pkg = fixture(name);
			WordprocessingMLPackage template = fixture(name);
			Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
			assertEquals(name, Texts.plainText(pkg, surface().placeholders(false)), Texts.plainText(template, new TextOptions().placeholders(false)));
		}
	}

	// --- made documents ---------------------------------------------------------------------------------

	private static String binding(String prefix, String xpath) {
		return "<" + prefix + ":dataBinding w:prefixMappings='' w:xpath='" + xpath + "' w:storeItemID='" + ITEM_ID + "'/>";
	}

	private static String control(String type, String xpath, String content) {
		return "<w:sdt><w:sdtPr>" + type + binding("w", xpath) + "</w:sdtPr><w:sdtContent>" + content + "</w:sdtContent></w:sdt>";
	}

	private static String section(String xpath, String... items) {
		StringBuilder sb = new StringBuilder("<w:sdt><w:sdtPr>" + binding("w15", xpath) + "<w15:repeatingSection/></w:sdtPr><w:sdtContent>");
		for (String item : items) sb.append("<w:sdt><w:sdtPr><w15:repeatingSectionItem/></w:sdtPr><w:sdtContent>").append(item).append("</w:sdtContent></w:sdt>");
		return sb.append("</w:sdtContent></w:sdt>").toString();
	}

	private static String p(String runs) {
		return "<w:p>" + runs + "</w:p>";
	}

	private static String r(String text) {
		return "<w:r><w:t xml:space='preserve'>" + text + "</w:t></w:r>";
	}

	private static WordprocessingMLPackage document(String body, String xml) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		main.setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString("<w:document" + NS + "><w:body>" + body + "</w:body></w:document>"));
		CustomXmlDataStoragePart cx = new CustomXmlDataStoragePart();
		CustomXmlDataStorage data = new CustomXmlDataStorageImpl();
		data.setDocument(XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(xml))));
		cx.setData(data);
		main.addTargetPart(cx);
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart();
		DatastoreItem dsi = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		dsi.setItemID(ITEM_ID);
		props.setJaxbElement(dsi);
		cx.addTargetPart(props);
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(bos.toByteArray()));
	}

	/** The items a document stores are read as they are, with the text of their own that Word lets each have. */
	@Test
	public void storedItemsKeepTheirOwnText() throws Exception {
		String[] items = new String[3];
		for (int i = 1; i <= 3; i++) items[i - 1] = p(r("own " + i + ": ") + control("<w:text/>", "/a/i[" + i + "]/n", r("old")));
		String xml = "<a><i><n>one</n></i><i><n>two</n></i><i><n>three</n></i></a>";
		assertEquals("own 1: one\nown 2: two\nown 3: three\n", text(document(section("/a/i", items), xml)));
		// a node more than there are items: the first again, for it
		assertEquals("own 1: one\nown 2: two\nown 1: three\n", text(document(section("/a/i", items[0], items[1]), xml)));
		// an item more than there are nodes
		WordprocessingMLPackage fewer = document(section("/a/i", items), "<a><i><n>one</n></i></a>");
		assertEquals("own 1: one\n", text(fewer));
		assertEquals("own 1: old\nown 2: old\nown 3: old\n", Texts.plainText(fewer, surface()));
	}

	@Test
	public void nestedSectionsAndRows() throws Exception {
		String inner = section("/a/i[1]/s", p(r("- ") + control("<w:text/>", "/a/i[1]/s[1]", r("old"))));
		WordprocessingMLPackage nested = document(section("/a/i", p(control("<w:text/>", "/a/i[1]/n[1]", r("old"))) + inner),
				"<a><i><n>one</n><s>x</s><s>y</s></i><i><n>two</n><s>z</s></i></a>");
		assertEquals("one\n- x\n- y\ntwo\n- z\n", text(nested));

		String row = "<w:tr><w:tc>" + p(control("<w:text/>", "/a/i[1]/n", r("old"))) + "</w:tc><w:tc>" + p(control("<w:text/>", "/a/i[1]/v", r("old"))) + "</w:tc></w:tr>";
		String table = "<w:tbl><w:tblPr/><w:tblGrid><w:gridCol w:w='900'/><w:gridCol w:w='900'/></w:tblGrid>" + section("/a/i", row) + "</w:tbl>" + p("");
		String text = text(document(table, "<a><i><n>one</n><v>1</v></i><i><n>two</n><v>2</v></i></a>"));
		has(text, "one\t1\ntwo\t2\n");
	}

	/** A cell's control, and a block's: the value in the first paragraph, which keeps its style and its number. */
	@Test
	public void cellsAndNumberedParagraphs() throws Exception {
		String table = "<w:tbl><w:tblPr/><w:tblGrid><w:gridCol w:w='900'/><w:gridCol w:w='900'/></w:tblGrid><w:tr>"
				+ control("", "/a/v", "<w:tc>" + p(r("old")) + p(r("older")) + "</w:tc>") + "<w:tc>" + p(r("beside")) + "</w:tc></w:tr></w:tbl>" + p("");
		has(text(document(table, "<a><v>new</v></a>")), "new\tbeside\n");
		// its block is at the paragraph's address, as the stored text's is
		for (TextOptions o : new TextOptions[] { new TextOptions(), surface() }) {
			TextBlock cells = Texts.of(document(table, "<a><v>new</v></a>"), o).blocks().get(0);
			assertEquals("body/0/0/0/0/0", cells.getRows().get(0).getCells().get(0).getBlocks().get(0).getAddress());
		}

		WordprocessingMLPackage pkg = document(control("", "/a/v", "<w:p><w:pPr><w:pStyle w:val='Heading2'/></w:pPr>" + r("old") + "</w:p>"), "<a><v>new</v></a>");
		TextBlock block = Texts.of(pkg, new TextOptions()).blocks().get(0);
		assertEquals("new", block.getText());
		assertEquals("Heading2", block.getStyle());
	}

	/** What isn't shown as its value's text: OpenDoPE's XHTML, a picture, and rich text bound by w15:dataBinding (Flat OPC). */
	@Test
	public void theOnesLeftAsStored() throws Exception {
		String xml = "<a><v>VALUE</v></a>";
		assertEquals("old\n", text(document(p(control("<w:tag w:val='od:xpath=x1&amp;od:ContentType=application/xhtml+xml'/>", "/a/v", r("old"))), xml)));
		assertEquals("old\n", text(document(p(control("<w:picture/>", "/a/v", r("old"))), xml)));
		String rich = "<w:sdt><w:sdtPr>" + binding("w15", "/a/v") + "</w:sdtPr><w:sdtContent>" + r("old") + "</w:sdtContent></w:sdt>";
		assertEquals("old\n", text(document(p(rich), xml)));
		assertEquals("no such node", "old\n", text(document(p(control("", "/a/other", r("old"))), xml)));
	}

	/** A check box's declared characters, and one in a symbol font that shows its state already. */
	@Test
	public void aCheckBoxsOwnCharacters() throws Exception {
		String box = "<w14:checkbox><w14:checked w14:val='0'/><w14:checkedState w14:val='00FE' w14:font='Wingdings'/><w14:uncheckedState w14:val='00A8' w14:font='Wingdings'/></w14:checkbox>";
		WordprocessingMLPackage pkg = document(p(control(box, "/a/v", "<w:r><w:sym w:font='Wingdings' w:char='00A8'/></w:r>")), "<a><v>false</v></a>");
		TextResult result = Texts.of(pkg, new TextOptions());
		assertEquals("\u00A8", result.blocks().get(0).getText());
		assertTrue(result.warnings().toString(), result.warnings().isEmpty());
		assertEquals("\u00FE\n", text(document(p(control(box, "/a/v", r("old"))), "<a><v>1</v></a>")));
	}
}
