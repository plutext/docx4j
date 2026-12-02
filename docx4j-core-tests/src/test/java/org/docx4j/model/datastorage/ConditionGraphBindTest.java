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
import java.io.StringReader;
import java.util.HashMap;
import java.util.Map;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.customXmlProperties.DatastoreItem;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.exceptions.LimitExceededException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePropertiesPart;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.utils.BoundedRun;
import org.junit.Test;
import org.opendope.conditions.Condition;
import org.opendope.conditions.Conditionref;
import org.opendope.conditions.Not;
import org.opendope.conditions.Xpathref;
import org.xml.sax.InputSource;

/**
 * OpenDoPE conditions which refer to each other (conditionref), bound through {@code Docx4J.bind}:
 *
 * <ul>
 * <li>a condition referred to from two places is evaluated once, and copied once for an instance of a repeat, so
 * conditions which each refer twice to the next bind in time proportional to their number (it was twice the work at
 * each level);</li>
 * <li>refs are followed one from another at most {@link Conditionref#MAX_CHAIN} deep: a longer chain is a
 * LimitExceededException naming that limit, before anything is bound;</li>
 * <li>a condition with no content (one written as a conditionref alone), and an empty and, or or not, are refused
 * by name;</li>
 * <li>a cycle is refused as it was.</li>
 * </ul>
 *
 * <p>Each document is built here.  The binds run on a thread with the JVM's default stack and a time limit
 * ({@link BoundedRun}).</p>
 */
public class ConditionGraphBindTest {

	private static final String ITEM_ID = "{A1B2C3D4-0000-4000-8000-0000000000C4}";
	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	/** xt holds of the data, xf doesn't; items is the repeat's two rows */
	private static final String XPATHS = "<xpaths xmlns=\"http://opendope.org/xpaths\">"
			+ "<xpath id=\"xt\"><dataBinding xpath=\"count(/root[1]/x[1])&gt;0\" storeItemID=\"" + ITEM_ID + "\"/></xpath>"
			+ "<xpath id=\"xf\"><dataBinding xpath=\"count(/root[1]/absent[1])&gt;0\" storeItemID=\"" + ITEM_ID + "\"/></xpath>"
			+ "<xpath id=\"items\"><dataBinding xpath=\"/root[1]/item\" storeItemID=\"" + ITEM_ID + "\"/></xpath>"
			+ "</xpaths>";

	private static final String DATA = "<root><x>1</x><item>i1</item><item>i2</item></root>";

	/** A content control kept where the condition holds, removed with its content where it doesn't */
	private static String conditional(String conditionId, String text) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"od:condition=" + conditionId + "\"/><w:id w:val=\"" + (1000 + text.hashCode() % 1000) + "\"/></w:sdtPr>"
				+ "<w:sdtContent><w:p><w:r><w:t>" + text + "</w:t></w:r></w:p></w:sdtContent></w:sdt>";
	}

	private static String repeat(String content) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"od:repeat=items\"/><w:id w:val=\"30\"/></w:sdtPr><w:sdtContent>"
				+ content + "</w:sdtContent></w:sdt>";
	}

	private static String leaf(String id, String xpathId) {
		return "<condition id=\"" + id + "\"><xpathref id=\"" + xpathId + "\"/></condition>";
	}

	/** c1 .. c(n-1), each "not the next"; cn the leaf: a chain of n-1 refs */
	private static String chain(int n, String leafXPath) {
		StringBuilder sb = new StringBuilder();
		for (int i = 1; i < n; i++) {
			sb.append("<condition id=\"c").append(i).append("\"><not><conditionref id=\"c").append(i + 1).append("\"/></not></condition>");
		}
		return sb.append(leaf("c" + n, leafXPath)).toString();
	}

	/** c1 .. c(n-1), each the and (or the or) of two refs to the next; cn the leaf */
	private static String doubling(int n, String operator, String leafXPath) {
		StringBuilder sb = new StringBuilder();
		for (int i = 1; i < n; i++) {
			sb.append("<condition id=\"c").append(i).append("\"><").append(operator).append("><conditionref id=\"c").append(i + 1)
					.append("\"/><conditionref id=\"c").append(i + 1).append("\"/></").append(operator).append("></condition>");
		}
		return sb.append(leaf("c" + n, leafXPath)).toString();
	}

	private static CustomXmlDataStoragePart xmlPart(String name, String xml) throws Exception {
		CustomXmlDataStoragePart part = new CustomXmlDataStoragePart(new PartName(name));
		CustomXmlDataStorage data = new CustomXmlDataStorageImpl();
		data.setDocument(XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(xml))));
		part.setData(data);
		return part;
	}

	/** A template of these blocks and conditions, with the data, saved and loaded again as a template is */
	private static WordprocessingMLPackage template(String blocks, String conditions) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		main.setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body><w:p><w:r><w:t>START</w:t></w:r></w:p>" + blocks
				+ "<w:p><w:r><w:t>END</w:t></w:r></w:p></w:body></w:document>"));

		CustomXmlDataStoragePart data = xmlPart("/customXml/item1.xml", DATA);
		main.addTargetPart(data);
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart(new PartName("/customXml/itemProps1.xml"));
		DatastoreItem dsi = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		dsi.setItemID(ITEM_ID);
		props.setJaxbElement(dsi);
		data.addTargetPart(props);

		main.addTargetPart(xmlPart("/customXml/item2.xml", XPATHS));
		main.addTargetPart(xmlPart("/customXml/item3.xml",
				"<conditions xmlns=\"http://opendope.org/conditions\">" + conditions + "</conditions>"));

		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(bos.toByteArray()));
		assertTrue("the conditions part is read as one", loaded.getMainDocumentPart().getConditionsPart() != null);
		assertTrue("the xpaths part is read as one", loaded.getMainDocumentPart().getXPathsPart() != null);
		return loaded;
	}

	/** Binds on a 1 MB thread, in time, and returns the document's text */
	private static String bound(String what, final WordprocessingMLPackage pkg) throws Exception {
		return BoundedRun.completes(what, () -> {
			Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
			return XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
	}

	private static int count(String xml, String text) {
		int n = 0;
		for (int i = xml.indexOf(text); i >= 0; i = xml.indexOf(text, i + 1)) n++;
		return n;
	}

	// ------------------------------------------------------------------ a condition referred to twice

	/** A plain condition, true and false: what the other cases' answers are measured against */
	@Test
	public void aConditionKeepsOrRemovesItsContent() throws Exception {
		String xml = bound("two leaves", template(conditional("t", "HOLDS") + conditional("f", "FAILS"),
				leaf("t", "xt") + leaf("f", "xf")));
		assertTrue(xml, xml.contains("START") && xml.contains("END"));
		assertEquals(xml, 1, count(xml, "HOLDS"));
		assertEquals(xml, 0, count(xml, "FAILS"));
	}

	/**
	 * Forty conditions, each the and of two refs to the next, over a leaf which holds: it holds.  And each the or
	 * of two refs to the next, over a leaf which doesn't: it doesn't.  (Evaluated afresh at each ref, either is two
	 * to the fortieth evaluations of the leaf.)
	 */
	@Test
	public void conditionsWhichEachReferTwiceToTheNextAreEvaluatedOnceEach() throws Exception {
		String xml = bound("and, 40 levels, true", template(conditional("c1", "HOLDS"), doubling(40, "and", "xt")));
		assertEquals(xml, 1, count(xml, "HOLDS"));

		xml = bound("or, 40 levels, false", template(conditional("c1", "FAILS"), doubling(40, "or", "xf")));
		assertEquals(xml, 0, count(xml, "FAILS"));
		assertTrue(xml, xml.contains("START") && xml.contains("END"));

		// the answer is the condition's, not the first one worked out: a false and a true in one bind
		xml = bound("and over false, or over true", template(conditional("c1", "FAILS") + conditional("d1", "HOLDS"),
				doubling(40, "and", "xf") + doubling(40, "or", "xt").replace("\"c", "\"d")));
		assertEquals(xml, 0, count(xml, "FAILS"));
		assertEquals(xml, 1, count(xml, "HOLDS"));
	}

	/** The same in a repeat of two rows: the condition is copied for each row, each of its conditions once */
	@Test
	public void inARepeatTheyAreCopiedOnceEach() throws Exception {
		String xml = bound("and, 30 levels, true, in a repeat",
				template(repeat(conditional("c1", "HOLDS")), doubling(30, "and", "xt")));
		assertEquals(xml, 2, count(xml, "HOLDS"));

		xml = bound("or, 30 levels, false, in a repeat",
				template(repeat(conditional("c1", "FAILS") + "<w:p><w:r><w:t>ROW</w:t></w:r></w:p>"), doubling(30, "or", "xf")));
		assertEquals(xml, 0, count(xml, "FAILS"));
		assertEquals(xml, 2, count(xml, "ROW"));
	}

	// ------------------------------------------------------------------ the chain limit

	/** A chain of 64 refs binds: "not" sixty-four times over a leaf which holds, so it holds */
	@Test
	public void aChainOfSixtyFourRefsBinds() throws Exception {
		assertEquals(64, Conditionref.MAX_CHAIN);
		String xml = bound("64 refs", template(conditional("c1", "HOLDS"), chain(65, "xt")));
		assertEquals(xml, 1, count(xml, "HOLDS"));

		xml = bound("63 refs", template(conditional("c1", "FAILS"), chain(64, "xt")));
		assertEquals(xml, 0, count(xml, "FAILS"));
	}

	/** One more ref, and a chain of 3,000, are refused by the limit, naming it; nothing runs out of stack */
	@Test
	public void aLongerChainIsRefusedNamingTheLimit() throws Exception {
		for (int conditions : new int[] { 66, 3001 }) {
			final WordprocessingMLPackage pkg = template(conditional("c1", "TEXT"), chain(conditions, "xt"));
			LimitExceededException e = BoundedRun.fails((conditions - 1) + " refs", LimitExceededException.class, () -> {
				Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
				return null;
			}, BoundedRun.DEFAULT_TIMEOUT_MS);
			assertFalse(e.getMessage(), e.isStackOverflow());
			assertEquals(64, e.getLimit());
			assertTrue(e.getMessage(), e.getMessage().contains("the chain of OpenDoPE conditionrefs from condition 'c")
					&& e.getMessage().contains("the limit of 64"));
		}
	}

	/** The walks themselves keep the limit, for a caller which hasn't had the graph checked; a cycle included */
	@Test
	public void theWalksKeepTheLimitThemselves() throws Exception {
		final Map<String, Condition> conditions = new HashMap<String, Condition>();
		for (int i = 1; i <= 3000; i++) {
			Conditionref ref = new Conditionref();
			ref.setId("c" + (i == 3000 ? 1 : i + 1)); // the last refers to the first: a cycle of 3,000
			Not not = new Not();
			not.setParticle(ref);
			Condition c = new Condition();
			c.setId("c" + i);
			c.setParticle(not);
			conditions.put(c.getId(), c);
		}
		final Map<String, org.opendope.xpaths.Xpaths.Xpath> xpaths = new HashMap<String, org.opendope.xpaths.Xpaths.Xpath>();
		LimitExceededException e = BoundedRun.fails("toString", LimitExceededException.class,
				() -> conditions.get("c1").toString(conditions, xpaths), BoundedRun.DEFAULT_TIMEOUT_MS);
		assertEquals(64, e.getLimit());
		e = BoundedRun.fails("evaluate", LimitExceededException.class,
				() -> conditions.get("c1").evaluate(null, null, conditions, xpaths), BoundedRun.DEFAULT_TIMEOUT_MS);
		assertEquals(64, e.getLimit());
		e = BoundedRun.fails("listXPaths", LimitExceededException.class, () -> {
			conditions.get("c1").listXPaths(new java.util.ArrayList<org.opendope.xpaths.Xpaths.Xpath>(), conditions, xpaths);
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		assertEquals(64, e.getLimit());

		// and the count is back at nothing afterwards: a short chain walks as usual
		Xpathref xpathref = new Xpathref();
		xpathref.setId("x");
		Condition leaf = new Condition();
		leaf.setId("c3");
		leaf.setParticle(xpathref);
		conditions.put("c3", leaf);
		org.opendope.xpaths.Xpaths.Xpath x = new org.opendope.xpaths.Xpaths.Xpath();
		x.setId("x");
		org.opendope.xpaths.Xpaths.Xpath.DataBinding binding = new org.opendope.xpaths.Xpaths.Xpath.DataBinding();
		binding.setXpath("/a");
		x.setDataBinding(binding);
		xpaths.put("x", x);
		assertEquals("not(not(/a))", conditions.get("c1").toString(conditions, xpaths));
	}

	// ------------------------------------------------------------------ a condition with no content; a cycle

	/** A condition written as a conditionref alone reads as one with no content: refused by name */
	@Test
	public void aConditionWithNoContentIsRefusedByName() throws Exception {
		final WordprocessingMLPackage pkg = template(conditional("c1", "TEXT"),
				"<condition id=\"c1\"><conditionref id=\"c2\"/></condition>" + leaf("c2", "xt"));
		Docx4JException e = BoundedRun.fails("a conditionref alone", Docx4JException.class, () -> {
			Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		assertTrue(e.getMessage(), e.getMessage().contains("OpenDoPE condition 'c1' has no content"));

		// asked of the condition itself, the same words, not a NullPointerException
		Condition empty = new Condition();
		empty.setId("c9");
		try {
			empty.toString(new HashMap<String, Condition>(), new HashMap<String, org.opendope.xpaths.Xpaths.Xpath>());
			throw new AssertionError("no exception");
		} catch (InputIntegrityException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("OpenDoPE condition 'c9' has no content"));
		}
	}

	/** An and, an or or a not with nothing in it is refused by name too, where each was a NullPointerException */
	@Test
	public void anEmptyAndOrOrNotIsRefusedByName() throws Exception {
		for (String operator : new String[] { "and", "or", "not" }) {
			final WordprocessingMLPackage pkg = template(conditional("c1", "TEXT"),
					"<condition id=\"c1\"><" + operator + "/></condition>");
			Docx4JException e = BoundedRun.fails("an empty " + operator, Docx4JException.class, () -> {
				Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
				return null;
			}, BoundedRun.DEFAULT_TIMEOUT_MS);
			assertTrue(e.getMessage(), e.getMessage().contains("OpenDoPE condition 'c1' has a")
					&& e.getMessage().contains(operator + " with no content"));
		}

		// asked of the and, or or not itself (a caller which hasn't had the graph checked)
		Map<String, Condition> conditions = new HashMap<String, Condition>();
		Map<String, org.opendope.xpaths.Xpaths.Xpath> xpaths = new HashMap<String, org.opendope.xpaths.Xpaths.Xpath>();
		org.opendope.conditions.Evaluable[] empties = { new org.opendope.conditions.And(), new org.opendope.conditions.Or(), new Not() };
		String[] words = { org.opendope.conditions.And.NO_CONTENT, org.opendope.conditions.Or.NO_CONTENT, Not.NO_CONTENT };
		for (int i = 0; i < empties.length; i++) {
			try {
				empties[i].evaluate(null, null, conditions, xpaths);
				throw new AssertionError("no exception");
			} catch (InputIntegrityException expected) {
				assertEquals(words[i], expected.getMessage());
			}
			try {
				empties[i].toString(conditions, xpaths);
				throw new AssertionError("no exception");
			} catch (InputIntegrityException expected) {
				assertEquals(words[i], expected.getMessage());
			}
			empties[i].mapIds(new HashMap<String, String>(), new HashMap<String, String>()); // nothing to map: no error
		}
	}

	/** Two conditions which refer to each other are refused as a cycle, as they were */
	@Test
	public void aCycleIsRefusedAsBefore() throws Exception {
		final WordprocessingMLPackage pkg = template(conditional("c1", "TEXT"),
				"<condition id=\"c1\"><not><conditionref id=\"c2\"/></not></condition>"
				+ "<condition id=\"c2\"><not><conditionref id=\"c1\"/></not></condition>");
		Docx4JException e = BoundedRun.fails("a cycle", Docx4JException.class, () -> {
			Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		assertTrue(e.getMessage(), e.getMessage().contains("Cyclic OpenDoPE condition detected"));
	}
}
