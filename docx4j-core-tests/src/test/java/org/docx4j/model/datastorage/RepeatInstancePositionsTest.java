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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.StringReader;
import java.util.Map;
import java.util.concurrent.Callable;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamReader;

import org.docx4j.XmlUtils;
import org.docx4j.wml.SdtElement;
import org.junit.Test;
import org.xml.sax.InputSource;

/**
 * CR-097: which repeat instances are shown, and so counted by a position condition, as RepeatInstancePositions
 * works it out from a stream, a DOM tree and a JAXB tree; and what it answers where an instance's w:id is missing
 * or not its own.
 */
public class RepeatInstancePositionsTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"";

	private static String sdt(String tag, String id, String content) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"" + tag + "\"/>" + (id == null ? "" : "<w:id w:val=\"" + id + "\"/>")
				+ "</w:sdtPr><w:sdtContent>" + content + "</w:sdtContent></w:sdt>";
	}

	private static String instance(String id, String content) {
		return sdt("od:rptd=r&amp;od:RptOcc=1", id, content);
	}

	private static final String P = "<w:p/>";
	private static final String FALSE = sdt("od:resultConditionFalse=c", "90", P);

	private static String body(String content) {
		return "<w:body " + NS + ">" + content + "</w:body>";
	}

	private static Map<Object, int[]> fromStream(String xml) throws Exception {
		XMLStreamReader reader = XMLInputFactory.newInstance().createXMLStreamReader(new StringReader(xml));
		return RepeatInstancePositions.scan(reader);
	}

	private static Map<Object, int[]> fromDom(String xml) throws Exception {
		return RepeatInstancePositions.scan(XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(xml))));
	}

	/** {position, last} of the instance with this id, from each of the three sources, which must agree */
	private static int[] position(String xml, String id) throws Exception {
		int[] stream = fromStream(xml).get(id);
		assertArrayEquals("DOM", stream, fromDom(xml).get(id));

		Object jaxb = XmlUtils.unwrap(XmlUtils.unmarshalString(xml));
		Map<Object, int[]> byObject = RepeatInstancePositions.scanJaxb(jaxb);
		int[] found = null;
		for (Map.Entry<Object, int[]> entry : byObject.entrySet()) {
			SdtElement sdt = (SdtElement) entry.getKey();
			if (sdt.getSdtPr().getId() != null && id.equals(sdt.getSdtPr().getId().getVal().toString())) found = entry.getValue();
		}
		assertArrayEquals("JAXB", stream, found);
		return stream;
	}

	@Test
	public void anInstanceHoldingOnlyPlaceholdersIsNotShown() throws Exception {
		String xml = body(instance("1", P) + instance("2", FALSE) + instance("3", P));
		assertArrayEquals(new int[] { 1, 2 }, position(xml, "1"));
		assertArrayEquals(new int[] { 0, 2 }, position(xml, "2"));
		assertArrayEquals(new int[] { 2, 2 }, position(xml, "3"));
	}

	@Test
	public void wrappersAreLookedThrough() throws Exception {
		String xml = body(instance("1", P)
				+ instance("2", sdt("od:condition=c", "91", FALSE))
				+ instance("3", sdt("plain", "92", ""))
				+ instance("4", "<w:customXml w:element=\"e\"><w:customXmlPr><w:placeholder w:val=\"x\"/></w:customXmlPr>" + FALSE + "</w:customXml>")
				+ instance("5", "<mc:AlternateContent><mc:Choice Requires=\"w14\">" + FALSE + "</mc:Choice><mc:Fallback/></mc:AlternateContent>")
				+ instance("6", "<w:customXml w:element=\"e\">" + P + "</w:customXml>"));
		assertArrayEquals(new int[] { 1, 2 }, position(xml, "1"));
		for (String hidden : new String[] { "2", "3", "4", "5" }) {
			assertArrayEquals(hidden, new int[] { 0, 2 }, position(xml, hidden));
		}
		assertArrayEquals(new int[] { 2, 2 }, position(xml, "6"));
	}

	@Test
	public void marksDoNotCount() throws Exception {
		String marks = "<w:bookmarkStart w:id=\"1\" w:name=\"b\"/><w:bookmarkEnd w:id=\"1\"/>"
				+ "<w:commentRangeStart w:id=\"2\"/><w:commentRangeEnd w:id=\"2\"/>"
				+ "<w:permStart w:id=\"3\" w:edGrp=\"everyone\"/><w:permEnd w:id=\"3\"/><w:proofErr w:type=\"spellStart\"/>"
				+ "<w:moveFromRangeStart w:id=\"4\" w:name=\"m\"/><w:moveFromRangeEnd w:id=\"4\"/>";
		String xml = body(instance("1", marks) + instance("2", marks + P));
		assertArrayEquals(new int[] { 0, 1 }, position(xml, "1"));
		assertArrayEquals(new int[] { 1, 1 }, position(xml, "2"));
	}

	/** An instance is shown where an instance in it is; the inner instances are counted among themselves */
	@Test
	public void nestedInstances() throws Exception {
		String inner = "od:rptd=inner&amp;od:RptOcc=";
		String xml = body(instance("1", sdt(inner + "2", "11", FALSE) + sdt(inner + "2", "12", P))
				+ instance("2", sdt(inner + "3", "21", FALSE))
				+ instance("3", sdt(inner + "4", "31", P)));
		assertArrayEquals(new int[] { 1, 2 }, position(xml, "1"));
		assertArrayEquals(new int[] { 0, 2 }, position(xml, "2"));
		assertArrayEquals(new int[] { 2, 2 }, position(xml, "3"));
		assertArrayEquals(new int[] { 0, 1 }, position(xml, "11"));
		assertArrayEquals(new int[] { 1, 1 }, position(xml, "12"));
		assertArrayEquals(new int[] { 0, 0 }, position(xml, "21"));
	}

	/** Instances are counted with those of their own parent and tag */
	@Test
	public void twoOccurrencesOfARepeatAreCountedApart() throws Exception {
		String other = "od:rptd=r&amp;od:RptOcc=2";
		String xml = body(instance("1", P) + instance("2", P) + sdt(other, "3", P)
				+ "<w:tbl><w:tr><w:tc>" + instance("4", P) + "</w:tc></w:tr></w:tbl>");
		assertArrayEquals(new int[] { 2, 2 }, position(xml, "2"));
		assertArrayEquals(new int[] { 1, 1 }, position(xml, "3"));
		assertArrayEquals(new int[] { 1, 1 }, position(xml, "4"));
	}

	/** No w:id, or one which two instances that differ share: no answer, and nothing thrown */
	@Test
	public void anIdMissingOrSharedHasNoAnswer() throws Exception {
		final String xml = body(instance(null, P) + instance("7", P) + instance("7", P) + instance("8", P));
		RepeatInstancePositions positions = new RepeatInstancePositions(new Callable<Map<Object, int[]>>() {
			public Map<Object, int[]> call() throws Exception {
				return fromStream(xml);
			}
		});
		assertNull(positions.get(null));
		assertNull(positions.get(RepeatInstancePositions.idKey("7")));
		assertNull(positions.get(RepeatInstancePositions.idKey("99")));
		assertArrayEquals(new int[] { 4, 4 }, positions.get(RepeatInstancePositions.idKey("8")));
		// by the object, each has its answer
		Map<Object, int[]> byObject = RepeatInstancePositions.scanJaxb(XmlUtils.unwrap(XmlUtils.unmarshalString(xml)));
		assertEquals(4, byObject.size());
	}

	/** A scan which fails leaves every position unknown; it is not thrown on */
	@Test
	public void aScanWhichFailsIsNotThrown() {
		RepeatInstancePositions positions = new RepeatInstancePositions(new Callable<Map<Object, int[]>>() {
			public Map<Object, int[]> call() throws Exception {
				throw new IllegalStateException("as a part which can't be read would");
			}
		});
		assertNull(positions.get("1"));
		assertNull(positions.get("1"));
	}

	@Test
	public void anIdIsKeyedAsANumber() {
		assertEquals("12", RepeatInstancePositions.idKey(" 012 "));
		assertEquals("-5", RepeatInstancePositions.idKey("-5"));
		assertEquals("x", RepeatInstancePositions.idKey("x"));
		assertNull(RepeatInstancePositions.idKey(""));
		assertNull(RepeatInstancePositions.idKey(null));
	}
}
