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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.TextUtils;
import org.docx4j.XmlUtils;
import org.docx4j.customXmlProperties.DatastoreItem;
import org.docx4j.jaxb.McMode;
import org.docx4j.jaxb.McSelection;
import org.docx4j.jaxb.McSplice;
import org.docx4j.mce.AlternateContent;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePropertiesPart;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.wml.P;
import org.docx4j.wml.SdtElement;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.xml.sax.InputSource;

/**
 * OpenDoPE binding of a content control directly inside an mc:Choice or mc:Fallback which the load kept whole
 * (docx4j.jaxb.mc.onLoad=preserve, CR-051 phase 2).  On the default path (BindingTraverserXSLT) OpenDoPEIntegrity,
 * RemovalHandler and OpenDoPEIntegrityAfterBinding transform the part into a JAXBResult, whose unmarshaller bound
 * every w:sdt in a branch as a row control (a branch's content is a lax any list, and the context answers "sdt" with
 * CTSdtRow), so a cell or a paragraph in one failed the bind ("Problems ensuring integrity"), whatever the control
 * (a true or false condition, a repeat, a plain control) and with the reverter or without.  The StAX path, whose
 * results the part unmarshals itself (McBranchSdt), was right; XmlUtils.prepareJAXBResult now binds as it does
 * (17.3.10), and each case here is bound on both paths and asserted the same.
 */
public class McBranchControlBindTest {

	private static final String REVERTER = "docx4j.model.datastorage.OpenDoPEReverter.Supported";
	private static final String IMPLEMENTATION = "docx4j.model.datastorage.BindingHandler.Implementation";
	private static final String MC_ON_LOAD = "docx4j.jaxb.mc.onLoad";

	private static final String ITEM_ID = "{7F1E6A52-0000-4000-8000-000000000712}";
	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String MC = "xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\""
			+ " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\"";

	private static final String DATA = "<root><a>yes</a></root>";

	private static String xpath(String id, String expression) {
		return "<xpath id=\"" + id + "\"><dataBinding xpath=\"" + expression + "\" storeItemID=\"" + ITEM_ID + "\"/></xpath>";
	}

	private static final String XPATHS = "<xpaths xmlns=\"http://opendope.org/xpaths\">"
			+ xpath("isYes", "/root[1]/a[1]='yes'")
			+ xpath("isNo", "/root[1]/a[1]='no'")
			+ xpath("none", "/root[1]/none")
			+ "</xpaths>";

	private static final String CONDITIONS = "<conditions xmlns=\"http://opendope.org/conditions\">"
			+ "<condition id=\"cYes\"><xpathref id=\"isYes\"/></condition>"
			+ "<condition id=\"cNo\"><xpathref id=\"isNo\"/></condition>"
			+ "</conditions>";

	private static final int REMOVING = Docx4J.FLAG_BIND_BIND_XML | Docx4J.FLAG_BIND_REMOVE_SDT;
	private static final int KEEPING = Docx4J.FLAG_BIND_BIND_XML;

	private String reverterBefore;
	private String implementationBefore;
	private String mcOnLoadBefore;

	@Before
	public void rememberProperties() {
		reverterBefore = Docx4jProperties.getProperties().getProperty(REVERTER);
		implementationBefore = Docx4jProperties.getProperties().getProperty(IMPLEMENTATION);
		mcOnLoadBefore = Docx4jProperties.getProperties().getProperty(MC_ON_LOAD);
		Docx4jProperties.setProperty(MC_ON_LOAD, "preserve");
	}

	@After
	public void restoreProperties() {
		restore(REVERTER, reverterBefore);
		restore(IMPLEMENTATION, implementationBefore);
		restore(MC_ON_LOAD, mcOnLoadBefore);
	}

	private static void restore(String key, String value) {
		if (value == null) {
			Docx4jProperties.getProperties().remove(key);
		} else {
			Docx4jProperties.setProperty(key, value);
		}
	}

	// ---- the templates

	private static String sdt(String tag, String content) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"" + tag + "\"/><w:id w:val=\"" + Math.abs(tag.hashCode() % 100000) + "\"/></w:sdtPr>"
				+ "<w:sdtContent>" + content + "</w:sdtContent></w:sdt>";
	}

	private static String tc(int width, String text) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"" + width + "\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>" + text + "</w:t></w:r></w:p></w:tc>";
	}

	private static String p(String text) {
		return "<w:p><w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	private static String ac(String choice, String fallback) {
		return "<mc:AlternateContent " + MC + "><mc:Choice Requires=\"w14\">" + choice + "</mc:Choice>"
				+ "<mc:Fallback>" + fallback + "</mc:Fallback></mc:AlternateContent>";
	}

	/** A table of one row: A, then what is given, then C */
	private static String row(String middle) {
		return "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"1000\"/><w:gridCol w:w=\"1500\"/><w:gridCol w:w=\"2000\"/></w:tblGrid>"
				+ "<w:tr>" + tc(1000, "A") + middle + tc(2000, "C") + "</w:tr></w:tbl>";
	}

	private static CustomXmlDataStoragePart xmlPart(String name, String xml) throws Exception {
		CustomXmlDataStoragePart part = new CustomXmlDataStoragePart(new PartName(name));
		CustomXmlDataStorage data = new CustomXmlDataStorageImpl();
		data.setDocument(XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(xml))));
		part.setData(data);
		return part;
	}

	/** A package with this in its body, saved and loaded again (in preserve mode, so mc:AlternateContent stays) */
	private static WordprocessingMLPackage template(String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		main.setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "<w:p/></w:body></w:document>"));

		CustomXmlDataStoragePart data = xmlPart("/customXml/item1.xml", DATA);
		main.addTargetPart(data);
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart(new PartName("/customXml/itemProps1.xml"));
		DatastoreItem dsi = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		dsi.setItemID(ITEM_ID);
		props.setJaxbElement(dsi);
		data.addTargetPart(props);
		main.addTargetPart(xmlPart("/customXml/item2.xml", XPATHS));
		main.addTargetPart(xmlPart("/customXml/item3.xml", CONDITIONS));

		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(bos.toByteArray()));
	}

	// ---- binding, and what it gave

	private static WordprocessingMLPackage bound(String body, boolean reverter, boolean stax, int flags) throws Exception {
		Docx4jProperties.setProperty(REVERTER, reverter);
		Docx4jProperties.setProperty(IMPLEMENTATION, stax ? "BindingTraverserStAX" : "BindingTraverserXSLT");
		WordprocessingMLPackage pkg = template(body);
		Docx4J.bind(pkg, (org.w3c.dom.Document) null, flags);
		return pkg;
	}

	/** The body as XML, without namespace declarations or sdtPr */
	private static String bodyXml(WordprocessingMLPackage pkg) {
		return XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement().getBody(), true, false)
				.replaceAll(" xmlns:[a-zA-Z0-9]+=\"[^\"]*\"", "")
				.replaceAll("<w:sdtPr>.*?</w:sdtPr>", "");
	}

	/** Bound on the default path and on StAX, with the reverter and without, the controls removed and kept: the same */
	private static void assertBindsAsStAXDoes(String body) throws Exception {
		for (boolean reverter : new boolean[] { false, true }) {
			for (int flags : new int[] { REMOVING, KEEPING }) {
				String how = (reverter ? "with" : "without") + " the reverter, controls " + (flags == REMOVING ? "removed" : "kept");
				String viaStAX = bodyXml(bound(body, reverter, true, flags));
				String viaXSLT = bodyXml(bound(body, reverter, false, flags));
				assertEquals(how, viaStAX, viaXSLT);
			}
		}
	}

	/** The first table's row: its cells, and a cell-level mc:AlternateContent as AC( choice | fallback ) */
	private static String rowOutline(WordprocessingMLPackage pkg) throws Exception {
		for (Object o : pkg.getMainDocumentPart().getContent()) {
			o = XmlUtils.unwrap(o);
			if (o instanceof Tbl) {
				StringBuilder sb = new StringBuilder();
				outline(((Tr) XmlUtils.unwrap(((Tbl) o).getContent().get(0))).getContent(), sb);
				return sb.toString().trim();
			}
		}
		throw new IllegalStateException("no table");
	}

	private static void outline(List<Object> content, StringBuilder sb) throws Exception {
		for (Object o : content) {
			o = XmlUtils.unwrap(o);
			if (o instanceof Tc) {
				sb.append("TC( ");
				for (Object block : ((Tc) o).getContent()) {
					block = XmlUtils.unwrap(block);
					if (block instanceof P) {
						StringWriter sw = new StringWriter();
						TextUtils.extractText(block, sw);
						sb.append(sw.toString().isEmpty() ? "[]" : sw.toString()).append(' ');
					} else {
						sb.append(block.getClass().getSimpleName()).append(' ');
					}
				}
				sb.append(") ");
			} else if (o instanceof AlternateContent) {
				sb.append("AC( ");
				String separator = "";
				for (Object branch : McSelection.branches((AlternateContent) o, McMode.ALL)) {
					sb.append(separator);
					outline(McSplice.contentOf(branch), sb);
					separator = "| ";
				}
				sb.append(") ");
			} else if (o instanceof SdtElement) {
				SdtElement sdt = (SdtElement) o;
				String tag = sdt.getSdtPr().getTag() == null ? "" : sdt.getSdtPr().getTag().getVal();
				sb.append(tag.replaceAll("^od:([A-Za-z]+)=.*$", "$1")).append("{ ");
				outline(sdt.getSdtContent().getContent(), sb);
				sb.append("} ");
			} else {
				sb.append(o.getClass().getSimpleName()).append(' ');
			}
		}
	}

	// ---- the cases: a cell-level control in a branch

	@Test
	public void aTrueConditionAroundACellInABranch() throws Exception {
		String body = row(ac(sdt("od:condition=cYes", tc(1500, "B")), tc(1500, "F")));
		assertBindsAsStAXDoes(body);
		assertEquals("TC( A ) AC( TC( B ) | TC( F ) ) TC( C )", rowOutline(bound(body, false, false, REMOVING)));
		assertEquals("TC( A ) AC( condition{ TC( B ) } | TC( F ) ) TC( C )", rowOutline(bound(body, false, false, KEEPING)));
	}

	@Test
	public void aFalseConditionAroundACellInABranch() throws Exception {
		String body = row(ac(sdt("od:condition=cNo", tc(1500, "B")), tc(1500, "F")));
		assertBindsAsStAXDoes(body);
		assertEquals("TC( A ) AC( TC( [] ) | TC( F ) ) TC( C )", rowOutline(bound(body, true, false, REMOVING)));
	}

	@Test
	public void aRepeatOfNoItemsAroundACellInABranch() throws Exception {
		assertBindsAsStAXDoes(row(ac(sdt("od:repeat=none", tc(1500, "B")), tc(1500, "F"))));
	}

	@Test
	public void aPlainControlAroundACellInABranch() throws Exception {
		assertBindsAsStAXDoes(row(ac(sdt("plain", tc(1500, "B")), tc(1500, "F"))));
	}

	// ---- a block-level control in a branch

	@Test
	public void aTrueConditionAroundAParagraphInABranch() throws Exception {
		assertBindsAsStAXDoes(ac(sdt("od:condition=cYes", p("B")), p("F")));
	}

	@Test
	public void aFalseConditionAroundAParagraphInABranch() throws Exception {
		assertBindsAsStAXDoes(ac(sdt("od:condition=cNo", p("B")), p("F")));
	}

	@Test
	public void aPlainControlAroundAParagraphInABranch() throws Exception {
		assertBindsAsStAXDoes(ac(sdt("plain", p("B")), p("F")));
	}

	// ---- a false condition around a cell-level mc:AlternateContent of two cells in each branch: each branch keeps both

	@Test
	public void aFalseConditionAroundTwoCellsInEachBranch() throws Exception {
		String body = row(sdt("od:condition=cNo", ac(tc(700, "B1") + tc(800, "B2"), tc(700, "F1") + tc(800, "F2"))));
		assertBindsAsStAXDoes(body);
		assertEquals("TC( A ) AC( TC( [] ) TC( [] ) | TC( [] ) TC( [] ) ) TC( C )", rowOutline(bound(body, false, false, REMOVING)));
	}
}
