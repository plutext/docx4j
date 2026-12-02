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
package org.docx4j.openpackaging.io3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.TextUtils;
import org.docx4j.convert.out.common.preprocess.PartialDeepCopy;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.PresentationMLPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.ImageBrokenPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.utils.BoundedRun;
import org.docx4j.utils.ResourceUtils;
import org.junit.Test;

/**
 * The walks along a package's relationships (the load, the save, Flat OPC XML out and in, the clone, the
 * conversion's working copy) take a package whose parts are chained thousands deep, each on a thread with the JVM's
 * default stack; they visit the parts in the order they always have; cycles end as before; and a relationship whose
 * target differs only in case from a part's name reaches that part.
 *
 * <p>The chained packages are built here, as zips.  The order is checked on packages from the test resources,
 * against a plain recursive statement of it.</p>
 */
public class RelationshipWalkTest {

	private static final String CHAIN_TYPE = "http://example.org/docx4j/test/chain";
	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	private static final String CONTENT_TYPES = "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
			+ "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
			+ "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
			+ "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
			+ "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>"
			+ "</Types>";

	private static final String DOCUMENT = "<w:document xmlns:w=\"" + W + "\"><w:body><w:p><w:r><w:t>BODY</w:t></w:r></w:p></w:body></w:document>";

	private static String rels(String... idTypeTarget) {
		StringBuilder sb = new StringBuilder("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
		for (int i = 0; i < idTypeTarget.length; i += 3) {
			sb.append("<Relationship Id=\"").append(idTypeTarget[i]).append("\" Type=\"").append(idTypeTarget[i + 1])
					.append("\" Target=\"").append(idTypeTarget[i + 2]).append("\"/>");
		}
		return sb.append("</Relationships>").toString();
	}

	private static byte[] zip(Map<String, String> entries) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			zip.setLevel(1);
			for (Map.Entry<String, String> e : entries.entrySet()) {
				zip.putNextEntry(new ZipEntry(e.getKey()));
				zip.write(("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" + e.getValue()).getBytes(StandardCharsets.UTF_8));
				zip.closeEntry();
			}
		}
		return out.toByteArray();
	}

	private static Map<String, String> base(String documentRels) {
		Map<String, String> entries = new LinkedHashMap<String, String>();
		entries.put("[Content_Types].xml", CONTENT_TYPES);
		entries.put("_rels/.rels", rels("rId1", Namespaces.DOCUMENT, "word/document.xml"));
		entries.put("word/document.xml", DOCUMENT);
		if (documentRels != null) entries.put("word/_rels/document.xml.rels", documentRels);
		return entries;
	}

	/**
	 * A document whose main part is related to /chain/p1.xml, that to /chain/p2.xml, and so on to the last: no part
	 * has more than one relationship, and the last has none.
	 */
	private static byte[] chain(int parts) throws Exception {
		Map<String, String> entries = base(rels("rId1", CHAIN_TYPE, "../chain/p1.xml"));
		for (int i = 1; i <= parts; i++) {
			entries.put("chain/p" + i + ".xml", "<link n=\"" + i + "\"/>");
			if (i < parts) entries.put("chain/_rels/p" + i + ".xml.rels", rels("rId1", CHAIN_TYPE, "p" + (i + 1) + ".xml"));
		}
		return zip(entries);
	}

	private static List<String> entryNames(byte[] zipped) throws Exception {
		List<String> names = new ArrayList<String>();
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipped))) {
			for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) names.add(e.getName());
		}
		return names;
	}

	private static byte[] saved(OpcPackage pkg, int flags) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		pkg.save(out, flags);
		return out.toByteArray();
	}

	private static <T> T in(String what, java.util.concurrent.Callable<T> task) {
		return BoundedRun.completes(what, task, 120_000);
	}

	// ------------------------------------------------------------------ a long chain

	private static final int LONG = 3000;

	/** A chain of 3,000 parts: loaded, every part there; saved, every part written in the chain's order */
	@Test
	public void aLongChainIsLoadedAndSaved() throws Exception {
		final byte[] docx = chain(LONG);
		final OpcPackage pkg = in("load", () -> OpcPackage.load(new ByteArrayInputStream(docx)));
		assertEquals(LONG + 1, pkg.getParts().getParts().size());
		assertNotNull(pkg.getParts().get(new PartName("/chain/p" + LONG + ".xml")));

		List<String> names = entryNames(in("save", () -> saved(pkg, Docx4J.FLAG_SAVE_ZIP_FILE)));
		List<String> expected = new ArrayList<String>();
		expected.add("[Content_Types].xml");
		expected.add("_rels/.rels");
		expected.add("word/document.xml");
		expected.add("word/_rels/document.xml.rels");
		for (int i = 1; i <= LONG; i++) {
			expected.add("chain/p" + i + ".xml");
			if (i < LONG) expected.add("chain/_rels/p" + i + ".xml.rels");
		}
		assertEquals(expected, names);
	}

	/** The same as Flat OPC XML, written and read back; and cloned */
	@Test
	public void aLongChainGoesThroughFlatOpcAndAClone() throws Exception {
		final byte[] docx = chain(LONG);
		final OpcPackage pkg = in("load", () -> OpcPackage.load(new ByteArrayInputStream(docx)));

		final byte[] flat = in("Flat OPC out", () -> saved(pkg, Docx4J.FLAG_SAVE_FLAT_XML));
		OpcPackage back = in("Flat OPC in", () -> OpcPackage.load(new ByteArrayInputStream(flat)));
		assertEquals(LONG + 1, back.getParts().getParts().size());
		assertNotNull(back.getParts().get(new PartName("/chain/p" + LONG + ".xml")));

		OpcPackage clone = in("clone", () -> pkg.clone());
		assertNotNull("the clone is made", clone);
		assertEquals(LONG + 1, clone.getParts().getParts().size());
	}

	/** The conversion's working copy of a chain of 30,000 (the copy's walk has the smallest frames of them) */
	@Test
	public void aVeryLongChainIsCopiedForAConversion() throws Exception {
		final int parts = 30000;
		final byte[] docx = chain(parts);
		final OpcPackage pkg = in("load", () -> OpcPackage.load(new ByteArrayInputStream(docx)));
		final Set<String> copied = new HashSet<String>();
		copied.add(Namespaces.DOCUMENT); // the kinds of part a conversion changes; the walk is the same for any
		OpcPackage copy = in("PartialDeepCopy", () -> PartialDeepCopy.process(pkg, copied));
		assertEquals(parts + 1, copy.getParts().getParts().size());
		assertNotNull(copy.getParts().get(new PartName("/chain/p" + parts + ".xml")));
		assertEquals("BODY", TextUtils.getText(((WordprocessingMLPackage) copy).getMainDocumentPart().getContents()));
	}

	// ------------------------------------------------------------------ cycles

	/** Parts related to each other, to themselves and back to the main part: each walk ends, each part once */
	@Test
	public void cyclesEndAsBefore() throws Exception {
		Map<String, String> entries = base(rels("rId1", CHAIN_TYPE, "../chain/a.xml", "rId2", CHAIN_TYPE, "../chain/b.xml"));
		entries.put("chain/a.xml", "<a/>");
		entries.put("chain/_rels/a.xml.rels", rels("rId1", CHAIN_TYPE, "b.xml", "rId2", CHAIN_TYPE, "a.xml"));
		entries.put("chain/b.xml", "<b/>");
		entries.put("chain/_rels/b.xml.rels", rels("rId1", CHAIN_TYPE, "a.xml", "rId2", Namespaces.DOCUMENT, "../word/document.xml"));
		final byte[] docx = zip(entries);

		final OpcPackage pkg = in("load", () -> OpcPackage.load(new ByteArrayInputStream(docx)));
		assertEquals(3, pkg.getParts().getParts().size());
		List<String> names = entryNames(in("save", () -> saved(pkg, Docx4J.FLAG_SAVE_ZIP_FILE)));
		assertEquals(java.util.Arrays.asList("[Content_Types].xml", "_rels/.rels", "word/document.xml",
				"word/_rels/document.xml.rels", "chain/a.xml", "chain/_rels/a.xml.rels", "chain/b.xml", "chain/_rels/b.xml.rels"), names);

		final byte[] flat = in("Flat OPC out", () -> saved(pkg, Docx4J.FLAG_SAVE_FLAT_XML));
		assertEquals(3, in("Flat OPC in", () -> OpcPackage.load(new ByteArrayInputStream(flat))).getParts().getParts().size());
		assertEquals(3, in("clone", () -> pkg.clone()).getParts().getParts().size());
		assertEquals(3, in("PartialDeepCopy", () -> PartialDeepCopy.process(pkg, null)).getParts().getParts().size());
	}

	// ------------------------------------------------------------------ a target which differs in case

	/**
	 * Two relationships to one part, the second spelling its name in another case: one part, reached by both
	 * (it was taken for a second part, which the package doesn't hold, and the load failed).
	 */
	@Test
	public void aTargetInAnotherCaseIsThePartAlreadyLoaded() throws Exception {
		Map<String, String> entries = base(rels("rId1", CHAIN_TYPE, "../chain/a.xml", "rId2", CHAIN_TYPE, "../CHAIN/A.XML"));
		entries.put("chain/a.xml", "<a/>");
		final byte[] docx = zip(entries);
		final WordprocessingMLPackage pkg = (WordprocessingMLPackage) in("load", () -> OpcPackage.load(new ByteArrayInputStream(docx)));
		assertEquals(2, pkg.getParts().getParts().size());
		RelationshipsPart rp = pkg.getMainDocumentPart().getRelationshipsPart();
		Part first = rp.getPart("rId1");
		assertNotNull(first);
		assertSame(first, rp.getPart("rId2"));
		assertEquals("/chain/a.xml", first.getPartName().getName());

		List<String> names = entryNames(in("save", () -> saved(pkg, Docx4J.FLAG_SAVE_ZIP_FILE)));
		assertEquals("written once: " + names, 1, count(names, "chain/a.xml"));
		assertEquals(5, names.size());
	}

	/**
	 * A relationship which spells its only target in another case than the zip entry's name ("Styles.xml" for
	 * styles.xml): the part is that entry, and is read.
	 */
	@Test
	public void aTargetInAnotherCaseThanItsEntryIsRead() throws Exception {
		Map<String, String> entries = base(rels("rId1", Namespaces.STYLES, "Styles.xml"));
		entries.put("word/styles.xml", "<w:styles xmlns:w=\"" + W + "\"><w:style w:type=\"paragraph\" w:styleId=\"Marked\">"
				+ "<w:name w:val=\"Marked\"/></w:style></w:styles>");
		final byte[] docx = zip(entries);
		final WordprocessingMLPackage pkg = (WordprocessingMLPackage) in("load", () -> OpcPackage.load(new ByteArrayInputStream(docx)));
		assertNotNull(pkg.getMainDocumentPart().getStyleDefinitionsPart());
		assertFalse(pkg.getMainDocumentPart().getStyleDefinitionsPart().isContentMissing());
		assertEquals("Marked", pkg.getMainDocumentPart().getStyleDefinitionsPart().getContents().getStyle().get(0).getStyleId());

		// and saved, it loads again with its styles
		final byte[] again = in("save", () -> saved(pkg, Docx4J.FLAG_SAVE_ZIP_FILE));
		WordprocessingMLPackage reloaded = (WordprocessingMLPackage) OpcPackage.load(new ByteArrayInputStream(again));
		assertEquals("Marked", reloaded.getMainDocumentPart().getStyleDefinitionsPart().getContents().getStyle().get(0).getStyleId());
	}

	/** A map which counts the times its keys or entries are gone through */
	@SuppressWarnings("serial")
	static final class CountingHashMap<K, V> extends java.util.HashMap<K, V> {
		int passes = 0;

		CountingHashMap(Map<K, V> content) {
			super(content);
		}

		@Override
		public Set<K> keySet() {
			passes++;
			return super.keySet();
		}

		@Override
		public Set<Map.Entry<K, V>> entrySet() {
			passes++;
			return super.entrySet();
		}

		@Override
		public java.util.Collection<V> values() {
			passes++;
			return super.values();
		}
	}

	/** As {@link CountingHashMap}, a TreeMap */
	@SuppressWarnings("serial")
	static final class CountingTreeMap<K, V> extends java.util.TreeMap<K, V> {
		int passes = 0;

		CountingTreeMap(Map<K, V> content) {
			super(content);
		}

		@Override
		public Set<K> keySet() {
			passes++;
			return super.keySet();
		}

		@Override
		public Set<Map.Entry<K, V>> entrySet() {
			passes++;
			return super.entrySet();
		}

		@Override
		public java.util.Collection<V> values() {
			passes++;
			return super.values();
		}
	}

	private static Object swap(Object owner, String field, java.util.function.Function<Object, Object> replacement) throws Exception {
		java.lang.reflect.Field f = owner.getClass().getDeclaredField(field);
		f.setAccessible(true);
		Object made = replacement.apply(f.get(owner));
		f.set(owner, made);
		return made;
	}

	/**
	 * A package of 20,000 entries, 5,000 of them parts the main part's relationships reach and the rest reached by
	 * nothing, each with an Override.  A part with no relationships of its own, and a part typed by its extension's
	 * Default, are each looked up by a name which nothing has; that lookup, which also finds a name of another case,
	 * doesn't go through every entry, or every Override, each time: the load goes through the store's entries a
	 * handful of times, not once per part, and the content types likewise.
	 */
	@Test
	@SuppressWarnings("unchecked")
	public void aNameWhichNothingHasIsNotLookedForInEveryEntry() throws Exception {
		final int reached = 5000, others = 15000;
		StringBuilder types = new StringBuilder(CONTENT_TYPES.substring(0, CONTENT_TYPES.length() - "</Types>".length()));
		for (int i = 1; i <= others; i++) {
			types.append("<Override PartName=\"/other/o").append(i).append(".xml\" ContentType=\"application/xml\"/>");
		}
		String[] relationships = new String[3 * reached];
		for (int i = 1; i <= reached; i++) {
			relationships[3 * (i - 1)] = "rId" + i;
			relationships[3 * (i - 1) + 1] = CHAIN_TYPE;
			relationships[3 * (i - 1) + 2] = "../chain/p" + i + ".xml";
		}
		Map<String, String> entries = base(rels(relationships));
		entries.put("[Content_Types].xml", types.append("</Types>").toString());
		for (int i = 1; i <= reached; i++) entries.put("chain/p" + i + ".xml", "<p/>");
		for (int i = 1; i <= others; i++) entries.put("other/o" + i + ".xml", "<o/>");
		final byte[] docx = zip(entries);
		assertEquals(reached + others + 4, entryNames(docx).size());

		// the store's entries, counted
		final org.docx4j.openpackaging.io3.stores.ZipPartStore store
				= new org.docx4j.openpackaging.io3.stores.ZipPartStore(new ByteArrayInputStream(docx));
		CountingHashMap<String, Object> stored = (CountingHashMap<String, Object>) swap(store, "partByteArrays",
				was -> new CountingHashMap<String, Object>((Map<String, Object>) was));
		assertEquals(reached + others + 4, stored.size());

		long start = System.nanoTime();
		final OpcPackage pkg = BoundedRun.completes("load", () -> new Load3(store).get(), BoundedRun.DEFAULT_TIMEOUT_MS);
		long loadMillis = (System.nanoTime() - start) / 1_000_000;
		assertEquals(reached + 1, pkg.getParts().getParts().size());
		assertTrue("the load went through the store's " + stored.size() + " entries " + stored.passes + " times, for "
				+ reached + " parts", stored.passes <= 4);

		// the Overrides, counted: the content type of each part, which its extension's Default gives
		CountingTreeMap<java.net.URI, Object> overrides = (CountingTreeMap<java.net.URI, Object>) swap(
				pkg.getContentTypeManager(), "overrideContentType",
				was -> new CountingTreeMap<java.net.URI, Object>((Map<java.net.URI, Object>) was));
		assertEquals(others + 2, overrides.size());
		for (int i = 1; i <= reached; i++) {
			assertEquals("application/xml", pkg.getContentTypeManager().getContentType(new PartName("/chain/p" + i + ".xml")));
		}
		assertEquals("an Override in another case is found", "application/xml",
				pkg.getContentTypeManager().getContentType(new PartName("/OTHER/O7.XML")));
		assertTrue("the content types went through the " + overrides.size() + " Overrides " + overrides.passes
				+ " times, for " + reached + " parts", overrides.passes <= 2);

		// an Override added, or taken away, is found, or not, at once
		pkg.getContentTypeManager().addOverrideContentType(new java.net.URI("/chain/Added.xml"), "text/x-added");
		assertEquals("text/x-added", pkg.getContentTypeManager().getContentType(new PartName("/chain/ADDED.xml")));
		pkg.getContentTypeManager().removeContentType(new PartName("/chain/Added.xml"));
		assertEquals("application/xml", pkg.getContentTypeManager().getContentType(new PartName("/chain/ADDED.xml")));

		start = System.nanoTime();
		List<String> names = entryNames(BoundedRun.completes("save", () -> saved(pkg, Docx4J.FLAG_SAVE_ZIP_FILE),
				BoundedRun.DEFAULT_TIMEOUT_MS));
		long saveMillis = (System.nanoTime() - start) / 1_000_000;
		assertEquals("the parts reached, the main part's relationships, and the three every package has", reached + 4, names.size());
		System.out.println("aNameWhichNothingHasIsNotLookedForInEveryEntry: load " + loadMillis + " ms, save " + saveMillis + " ms");
	}

	private static int count(List<String> names, String name) {
		int n = 0;
		for (String s : names) if (s.equalsIgnoreCase(name)) n++;
		return n;
	}

	// ------------------------------------------------------------------ the order of a save

	/**
	 * The order a save writes a package's parts in, stated as the recursion it was: each relationship in turn (not a
	 * hyperlink, not external); its part, unless written already; then the part's relationships, if it has any, and
	 * all that they reach; then the next relationship.
	 */
	private static void expectedOrder(RelationshipsPart rp, Set<String> seen, List<String> order) {
		for (Relationship r : rp.getRelationships().getRelationship()) {
			if (Namespaces.HYPERLINK.equals(r.getType())) continue;
			if ("External".equals(r.getTargetMode())) continue;
			Part part = rp.getPart(r);
			String name = part.getPartName().getName().substring(1);
			if (!seen.add(name.toLowerCase(Locale.ROOT))) continue;
			if (!(part instanceof ImageBrokenPart) && !part.isContentMissing()) order.add(name);
			RelationshipsPart own = part.getRelationshipsPart(false);
			if (own != null && own.getRelationships().getRelationship().size() > 0) {
				order.add(own.getPartName().getName().substring(1));
				expectedOrder(own, seen, order);
			}
		}
	}

	private static void assertSavedInTheOrderOfTheRecursion(String resource) throws Exception {
		OpcPackage pkg = OpcPackage.load(ResourceUtils.getResource(resource));
		List<String> expected = new ArrayList<String>();
		expected.add("[Content_Types].xml");
		expected.add("_rels/.rels");
		expectedOrder(pkg.getRelationshipsPart(), new HashSet<String>(), expected);
		List<String> names = entryNames(saved(pkg, Docx4J.FLAG_SAVE_ZIP_FILE));
		assertTrue(resource + ": more than a handful of parts, " + names.size(), names.size() > 8);
		assertEquals(resource, expected, names);
	}

	@Test
	public void aSaveWritesThePartsInTheOrderItAlwaysHas() throws Exception {
		assertSavedInTheOrderOfTheRecursion("loadAndSave.docx");
		assertSavedInTheOrderOfTheRecursion("loadAndSave.pptx");
		assertSavedInTheOrderOfTheRecursion("loadAndSave.xlsx");
		assertSavedInTheOrderOfTheRecursion("strict/strict-sample-docx.docx");
	}

	/** One slide of a presentation saved alone (the save's one subclass): its slide, and what the slide reaches */
	@Test
	public void oneSlideIsSavedAlone() throws Exception {
		PresentationMLPackage pptx = (PresentationMLPackage) OpcPackage.load(ResourceUtils.getResource("loadAndSave.pptx"));
		int slides = pptx.getMainPresentationPart().getSlideCount();
		assertTrue("a presentation of several slides, " + slides, slides > 1);
		PresentationMLPackage one = pptx.partialClone(new int[] { 0 });
		assertNotNull(one);
		assertEquals(1, one.getMainPresentationPart().getSlideCount());
		assertEquals("the source presentation is as it was", slides, pptx.getMainPresentationPart().getSlideCount());
		List<String> names = entryNames(saved(one, Docx4J.FLAG_SAVE_ZIP_FILE));
		int slideParts = 0;
		for (String n : names) if (n.matches("ppt/slides/[^/]+\\.xml")) slideParts++;
		assertEquals(names.toString(), 1, slideParts);
	}

	// ------------------------------------------------------------------ the pieces

	/** A failure deep in a save is named at each level, the package's own relationships outermost */
	@Test
	public void aFailureIsNamedAtEachLevelOutermostLast() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		RelationshipWalk walk = new RelationshipWalk();
		walk.push(pkg.getRelationshipsPart());
		walk.push(pkg.getMainDocumentPart().getRelationshipsPart());
		RelationshipWalk.Message of = in -> "in " + in.getSourceP().getPartName();
		IllegalStateException cause = new IllegalStateException("the cause");
		Docx4JException e = walk.failedAt(walk.peek(), cause, of);
		assertEquals("in /", e.getMessage());
		assertEquals("in /word/document.xml", e.getCause().getMessage());
		assertSame(cause, e.getCause().getCause());

		// very deep: the innermost and outermost levels named, the cause still there, the chain short
		for (int i = 0; i < 500; i++) walk.push(pkg.getMainDocumentPart().getRelationshipsPart());
		e = walk.failedAt(walk.peek(), cause, of);
		assertEquals("in /", e.getMessage());
		int links = 0;
		Throwable t = e;
		boolean said = false;
		while (t.getCause() != null) {
			said |= t.getMessage().contains("470 levels of relationships");
			t = t.getCause();
			links++;
		}
		assertSame(cause, t);
		assertEquals(32, links);
		assertTrue(said);
	}

	@Test
	public void namesHandledAreComparedWithoutRegardToCase() {
		RelationshipWalk.NamesHandled handled = new RelationshipWalk.NamesHandled();
		assertNull(handled.get("word/Styles.xml"));
		assertNull(handled.put("word/Styles.xml", "word/Styles.xml"));
		assertEquals("word/Styles.xml", handled.get("word/styles.xml"));
		assertEquals("word/Styles.xml", handled.get("WORD/STYLES.XML"));
		assertTrue(handled.containsKey("Word/styles.xml"));
		assertEquals("the name as first put stands", "word/Styles.xml", handled.put("word/styles.xml", "word/styles.xml"));
		assertEquals("word/Styles.xml", handled.get("word/styles.xml"));
		assertEquals(1, handled.size());
		assertNull(handled.get("word/style.xml"));
	}
}
