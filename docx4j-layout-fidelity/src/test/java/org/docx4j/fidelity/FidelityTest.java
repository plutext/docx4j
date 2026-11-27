package org.docx4j.fidelity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.docx4j.convert.out.fo.FopCapabilities;
import org.docx4j.fidelity.compare.LayoutComparison;
import org.docx4j.fidelity.corpus.Corpus;
import org.docx4j.fidelity.corpus.Probe;
import org.junit.Test;

/**
 * End-to-end: generate the corpus, render it with docx4j+FOP, compare against a
 * golden directory and write the report to target/fidelity/report.
 *
 * The golden directory is given by the system property {@code docx4j.fidelity.golden}
 * (or the environment variable {@code DOCX4J_FIDELITY_GOLDEN}); without it the test
 * is skipped. Phase 0 asserts only that the pipeline ran; tolerances that fail the
 * build arrive with the phases that make them achievable.
 */
public class FidelityTest {

	/**
	 * The probes Apache FOP 2.12 cannot lay out (no PDF), each an Apache FOP defect the docx4j FO renderer fixes; on
	 * Apache FOP ({@code -Papache-fop}) these, and only these, fail. Take a probe out when Apache's release has the fix.
	 */
	static final Map<String, String> APACHE_FOP_CANNOT = new TreeMap<>();
	static {
		// FOP-3354 is on Apache's main (bed50fc76, 2026-10-14), a day after 2.12 branched (1e2519e23): expect these two
		// to render on Apache's next release
		String sideFloat = "FOP-3354: a side float reaching into a following table (Enterprise CR-001 §6.6 item 45); "
				+ "fixed on Apache's main after 2.12 branched, so its next release renders it";
		APACHE_FOP_CANNOT.put("float-top-crossing-table", sideFloat);
		APACHE_FOP_CANNOT.put("table-floating-gap-text", sideFloat);
		// FOP-2918's pull request #115 is open (not on Apache's main at 8c1244295, 2026-11-26)
		APACHE_FOP_CANNOT.put("surrogate-pairs-bidi", "FOP-2918: a surrogate pair in right-to-left text (fop/CR-008); "
				+ "its pull request #115 not merged");
	}

	/**
	 * Every probe renders, each on its own, so one that fails does not hide those after it. On the docx4j FO renderer
	 * (the harness's default) all of them; on Apache FOP all but {@link #APACHE_FOP_CANNOT}.
	 */
	@Test
	public void corpusGeneratesAndRenders() throws Exception {
		File corpus = new File("target/fidelity/corpus");
		Corpus.generate(corpus);
		assertTrue(new File(corpus, "corpus.txt").exists());
		File out = new File("target/fidelity/fop");
		out.mkdirs();
		boolean fork = FopCapabilities.get().isDocx4jRenderer();
		Map<String, String> failed = new TreeMap<>();
		for (File docx : Fidelity.docxFiles(corpus)) {
			String id = docx.getName().replaceAll("\\.docx$", "");
			try {
				Fidelity.renderOne(docx, out, id);
			} catch (Throwable t) { // FOP's own asserts too: surefire runs with -ea
				Throwable root = t;
				while (root.getCause() != null) root = root.getCause();
				failed.put(id, String.valueOf(root) + (root.getStackTrace().length > 0 ? " at " + root.getStackTrace()[0] : ""));
			}
		}
		String renderer = FopCapabilities.get().describe();
		for (Probe p : Corpus.all()) {
			if (!Fidelity.selected(p.id + ".docx")) continue;
			if (!fork && APACHE_FOP_CANNOT.containsKey(p.id)) {
				assertTrue(p.id + " renders on " + renderer + ": take it out of APACHE_FOP_CANNOT (" + APACHE_FOP_CANNOT.get(p.id) + ")",
						failed.containsKey(p.id));
			} else {
				assertFalse(p.id + " on " + renderer + ": " + failed.get(p.id), failed.containsKey(p.id));
				assertTrue(p.id, new File(out, p.id + ".pdf").length() > 0);
			}
		}
	}

	/**
	 * The compatMode column comes from the document's own w:compatSetting, not from the
	 * leading number of the file name (which disagrees with it often enough to be
	 * useless, and which eight documents of the real-document sample do not have at
	 * all).
	 */
	@Test
	public void compatModeComesFromTheDocument() throws Exception {
		File dir = new File("target/fidelity/compat");
		dir.mkdirs();

		File declared = new File(dir, "99_named_wrongly.docx");
		org.docx4j.fidelity.corpus.Doc.create(12).pkg().save(declared);
		assertEquals("12", Fidelity.compatMode(declared));

		File none = new File(dir, "15_no_compat_setting.docx");
		// createPackage states mode 15 since 17.3.0 (Word 365's settings), so take them out
		org.docx4j.openpackaging.packages.WordprocessingMLPackage pkg
				= org.docx4j.openpackaging.packages.WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getDocumentSettingsPart().getJaxbElement().setCompat(null);
		pkg.save(none);
		assertEquals("", Fidelity.compatMode(none));
	}

	@Test
	public void compareAgainstGoldens() throws Exception {
		String golden = System.getProperty("docx4j.fidelity.golden", System.getenv("DOCX4J_FIDELITY_GOLDEN"));
		assumeTrue("no golden dir configured (-Ddocx4j.fidelity.golden=...)", golden != null && new File(golden).isDirectory());
		File corpus = new File("target/fidelity/corpus");
		Corpus.generate(corpus);
		File fop = new File("target/fidelity/fop");
		Fidelity.render(corpus, fop);
		List<LayoutComparison.Result> results = Fidelity.compare(new File(golden), fop, new File("target/fidelity/report"), 100);
		assertFalse(results.isEmpty());
		assertTrue(new File("target/fidelity/report/index.html").exists());
	}
}
