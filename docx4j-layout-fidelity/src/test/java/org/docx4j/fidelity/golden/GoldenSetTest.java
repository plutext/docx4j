/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.fidelity.golden;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * A golden set's declaration: a run into an empty folder declares the set, a run that matches goes ahead, and a
 * run from another corpus, into another resaved folder or in another mode stops with nothing written - the two
 * runs of 2026-12-08 among them.
 */
public class GoldenSetTest {

	private Path root;
	private File probes, probeGoldens, probeResaved, bench, benchGoldens, benchResaved;

	@Before
	public void setUp() throws Exception {
		root = Files.createTempDirectory("goldenset");
		probes = corpus("corpus", "actualtext-clusters", "anchor-in-cell-row-height", "wp-justification-alone-compat14");
		bench = corpus("ndb-corpus", "041ec70002_3382", "5fbd8a7228_39cd");
		probeGoldens = dir("goldens-nofields");
		probeResaved = dir("resaved-nofields");
		benchGoldens = dir("ndb-goldens-nofields");
		benchResaved = dir("ndb-resaved-nofields");
	}

	@After
	public void tearDown() throws Exception {
		try (java.util.stream.Stream<Path> s = Files.walk(root)) {
			s.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
		}
	}

	private File dir(String name) {
		File d = root.resolve(name).toFile();
		d.mkdirs();
		return d;
	}

	private File corpus(String name, String... ids) throws Exception {
		File d = dir(name);
		for (String id : ids) Files.write(new File(d, id + ".docx").toPath(), new byte[] { 'P', 'K' });
		return d;
	}

	private static File[] docx(File corpus) {
		File[] f = corpus.listFiles((d, n) -> n.endsWith(".docx"));
		java.util.Arrays.sort(f);
		return f;
	}

	private static void pdf(File goldens, String id) throws Exception {
		Files.write(new File(goldens, id + ".pdf").toPath(), new byte[] { '%' });
	}

	private static void manifest(File goldens, String... lines) throws Exception {
		Files.write(new File(goldens, "golden-manifest.properties").toPath(),
				(String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
	}

	private String check(File corpus, File goldens, File resaved, String fieldUpdate, String markup) throws Exception {
		return GoldenSet.check(corpus, docx(corpus), goldens, resaved, fieldUpdate, markup, false);
	}

	@Test
	public void theFirstRunDeclaresTheSetAndAMatchingRunGoesAhead() throws Exception {
		assertNull(check(bench, benchGoldens, benchResaved, "off", "inline"));
		Map<String, String> d = GoldenSet.read(new File(benchGoldens, GoldenSet.FILE));
		assertEquals(GoldenSet.path(bench), d.get("corpus"));
		assertEquals(GoldenSet.path(benchResaved), d.get("resaved"));
		assertEquals("off", d.get("fieldUpdate"));
		assertEquals("inline", d.get("markup"));
		assertNull(check(bench, benchGoldens, benchResaved, "off", "inline"));
		assertNull("a run without resaves still matches", check(bench, benchGoldens, null, "off", "inline"));
	}

	/** 16:20: the probe corpus run into the bench set's folders. */
	@Test
	public void anotherCorpusIntoADeclaredSetStops() throws Exception {
		assertNull(check(bench, benchGoldens, benchResaved, "off", "inline"));
		String refusal = check(probes, benchGoldens, benchResaved, "off", "inline");
		assertNotNull(refusal);
		assertTrue(refusal, refusal.contains("corpus: the set's " + GoldenSet.path(bench)));
		assertTrue(refusal, refusal.contains("Nothing was converted"));
	}

	/** 16:22: the probe set, the markup switch of the bench set's command line still on. */
	@Test
	public void anotherMarkupModeStops() throws Exception {
		assertNull(check(probes, probeGoldens, probeResaved, "off", "off"));
		String refusal = check(probes, probeGoldens, probeResaved, "off", "inline");
		assertNotNull(refusal);
		assertTrue(refusal, refusal.contains("markup: the set's off, this run's inline"));
		assertNotNull(check(probes, probeGoldens, probeResaved, "on", "off"));
	}

	@Test
	public void anotherResavedFolderStops() throws Exception {
		assertNull(check(probes, probeGoldens, probeResaved, "off", "off"));
		String refusal = check(probes, probeGoldens, benchResaved, "off", "off");
		assertNotNull(refusal);
		assertTrue(refusal, refusal.contains("resaved: the set's"));
	}

	@Test
	public void aSetChangeReDeclares() throws Exception {
		assertNull(check(probes, probeGoldens, probeResaved, "off", "off"));
		assertNull(GoldenSet.check(probes, docx(probes), probeGoldens, probeResaved, "on", "off", true));
		assertEquals("on", GoldenSet.read(new File(probeGoldens, GoldenSet.FILE)).get("fieldUpdate"));
		assertNull(check(probes, probeGoldens, probeResaved, "on", "off"));
	}

	/** A set cut before 17.3.9 has no declaration: its PDFs and its manifest's last run stand in for one. */
	@Test
	public void anUndeclaredSetIsCheckedAgainstItsPdfsAndLastRun() throws Exception {
		pdf(benchGoldens, "041ec70002_3382");
		pdf(benchGoldens, "5fbd8a7228_39cd");
		manifest(benchGoldens, "# run 2026-12-08T13:40", "fieldUpdate=off", "markup=inline", "041ec70002_3382.fonts=CourierNewPSMT");
		String refusal = check(probes, benchGoldens, benchResaved, "off", "inline");
		assertNotNull(refusal);
		assertTrue(refusal, refusal.contains("none of the 3 documents"));
		assertTrue("nothing declared after a refusal", !new File(benchGoldens, GoldenSet.FILE).exists());
		assertNotNull(check(bench, benchGoldens, benchResaved, "off", "off"));
		assertNull(check(bench, benchGoldens, benchResaved, "off", "inline"));
		assertEquals("inline", GoldenSet.read(new File(benchGoldens, GoldenSet.FILE)).get("markup"));
	}

	@Test
	public void theLastRunIsTheLastBlockAndStatesOnlyWhatItStates() throws Exception {
		manifest(probeGoldens, "# run 1", "fieldUpdate=on", "markup=off", "# run 2", "fieldUpdate=off");
		Map<String, String> last = GoldenSet.lastRun(new File(probeGoldens, "golden-manifest.properties"));
		assertEquals("off", last.get("fieldUpdate"));
		assertNull(last.get("markup"));
	}

	@Test
	public void foldersCompareAcrossSlashes() {
		assertTrue(GoldenSet.samePath("/a/b/corpus", "/a/b/corpus/"));
		assertTrue(GoldenSet.samePath("X:\\fidelity\\corpus", "X:/fidelity/corpus"));
		assertTrue(!GoldenSet.samePath("X:\\fidelity\\corpus", "X:\\fidelity\\ndb\\corpus"));
	}
}
