/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.fidelity.golden;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a golden set is cut from and how, declared once beside its PDFs ({@value #FILE}) and checked before a
 * run writes anything into the set (17.3.9).
 *
 * <p>A set's PDFs compare with each other only when they were cut from one corpus folder, with one field-update
 * mode and one review-markup mode, and its resaves only when they went into one folder.  On 2026-12-08 two runs
 * typed by hand broke that, and the runner noticed neither: the first pointed the probe corpus at the bench
 * set's folders (three probe goldens and two resaves among the bench's 872 documents, and their lines in its
 * manifest); the second cut five probes into the probe set with the bench set's {@code showMarkup=inline}
 * still on the command line, where every other probe was cut with the markup hidden.</p>
 *
 * <p>The declaration holds {@code corpus}, {@code resaved} (once a run writes resaves), {@code fieldUpdate} and
 * {@code markup}, one {@code key=value} line each.  A run that differs in any of them stops before Word is
 * started, naming each difference; {@code -Dfidelity.setChange=true} makes the run the set's new declaration
 * instead, and the manifest records that it did.  A set from before the declaration (PDFs, but no
 * {@value #FILE}) is checked against what it does record: at least one of the corpus's documents must already
 * have a golden in it (none means another set's folder), and the field-update and markup modes of its
 * manifest's last run, where that run states them, must be this run's.  It is then declared with this run's
 * values.  An empty folder is simply declared.</p>
 */
final class GoldenSet {

	/** The declaration's file name, in the set's golden folder. */
	static final String FILE = "golden-set.properties";

	/** {@code -Dfidelity.setChange=true}: this run deliberately re-declares the set. */
	static final String CHANGE_PROPERTY = "fidelity.setChange";

	private GoldenSet() {}

	/**
	 * Null where the run may go ahead, having declared the set where it was not declared (or was re-declared,
	 * or gained a resaved folder); otherwise why it may not, for the operator, with nothing written.
	 *
	 * @param docx the corpus's documents this run would convert
	 * @param resavedDir null where the run writes no resaves
	 * @param fieldUpdate {@link ConversionScript#intendedMode()}
	 * @param markup {@link ConversionScript#intendedMarkup()}
	 */
	static String check(File corpusDir, File[] docx, File goldenDir, File resavedDir, String fieldUpdate,
			String markup, boolean change) throws IOException {
		Map<String, String> run = new LinkedHashMap<String, String>();
		run.put("corpus", path(corpusDir));
		if (resavedDir != null) run.put("resaved", path(resavedDir));
		run.put("fieldUpdate", fieldUpdate);
		run.put("markup", markup);
		File file = new File(goldenDir, FILE);
		if (change) {
			write(file, run, "re-declared by a run with -D" + CHANGE_PROPERTY + "=true");
			return null;
		}
		List<String> differences = new ArrayList<String>();
		if (file.isFile()) {
			Map<String, String> declared = read(file);
			for (Map.Entry<String, String> e : run.entrySet()) {
				String was = declared.get(e.getKey());
				if (was == null) continue; // a resaved folder the set did not have yet
				boolean same = e.getKey().equals("corpus") || e.getKey().equals("resaved")
						? samePath(was, e.getValue()) : was.equals(e.getValue());
				if (!same) differences.add(e.getKey() + ": the set's " + was + ", this run's " + e.getValue());
			}
			if (differences.isEmpty()) {
				if (resavedDir != null && !declared.containsKey("resaved")) {
					declared.put("resaved", run.get("resaved"));
					write(file, declared, "its resaved folder added by the first run that wrote one");
				}
				return null;
			}
			return refusal(goldenDir, differences, "declared in " + file);
		}
		String[] pdfs = goldenDir.list((d, n) -> n.endsWith(".pdf"));
		if (pdfs != null && pdfs.length > 0) {
			java.util.Set<String> have = new java.util.HashSet<String>();
			for (String p : pdfs) have.add(p.substring(0, p.length() - ".pdf".length()));
			int overlap = 0;
			for (File f : docx) {
				if (have.contains(f.getName().replaceAll("\\.docx$", ""))) overlap++;
			}
			if (overlap == 0) {
				differences.add("corpus: none of the " + docx.length + " documents in " + corpusDir
						+ " has a golden among the set's " + pdfs.length + " PDFs, so this is another set's folder");
			}
			Map<String, String> last = lastRun(new File(goldenDir, "golden-manifest.properties"));
			for (String key : new String[] { "fieldUpdate", "markup" }) {
				String was = last.get(key);
				if (was != null && !was.equals(run.get(key))) {
					differences.add(key + ": the set's last run " + was + ", this run's " + run.get(key));
				}
			}
			if (!differences.isEmpty()) {
				return refusal(goldenDir, differences, "read from the set's PDFs and its manifest's last run");
			}
		}
		write(file, run, pdfs != null && pdfs.length > 0
				? "declared by the first run after 17.3.9 into a set already cut, which agreed with it"
				: "declared by the run that started the set");
		return null;
	}

	private static String refusal(File goldenDir, List<String> differences, String source) {
		StringBuilder sb = new StringBuilder("STOPPED: this run does not match the golden set in " + goldenDir
				+ " (" + source + "):");
		for (String d : differences) sb.append(System.lineSeparator()).append("  ").append(d);
		sb.append(System.lineSeparator()).append("Nothing was converted or written. Check the folders and the -D options;")
				.append(" if the set really is to change, run again with -D").append(CHANGE_PROPERTY).append("=true.");
		return sb.toString();
	}

	/** The {@code fieldUpdate=} and {@code markup=} of a manifest's last {@code # run} block, those it states. */
	static Map<String, String> lastRun(File manifest) throws IOException {
		Map<String, String> last = new LinkedHashMap<String, String>();
		if (!manifest.isFile()) return last;
		for (String line : Files.readAllLines(manifest.toPath(), StandardCharsets.UTF_8)) {
			if (line.startsWith("# run ")) last.clear();
			else if (line.startsWith("fieldUpdate=")) last.put("fieldUpdate", line.substring("fieldUpdate=".length()));
			else if (line.startsWith("markup=")) last.put("markup", line.substring("markup=".length()));
		}
		return last;
	}

	static Map<String, String> read(File file) throws IOException {
		Map<String, String> m = new LinkedHashMap<String, String>();
		for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
			if (line.isEmpty() || line.startsWith("#")) continue;
			int eq = line.indexOf('=');
			if (eq > 0) m.put(line.substring(0, eq), line.substring(eq + 1));
		}
		return m;
	}

	private static void write(File file, Map<String, String> values, String why) throws IOException {
		StringBuilder sb = new StringBuilder();
		sb.append("# The golden set in this folder: what its PDFs are cut from and how (WordGoldenRunner, GoldenSet).")
				.append('\n').append("# A run that differs stops; -D").append(CHANGE_PROPERTY)
				.append("=true re-declares the set.").append('\n')
				.append("# ").append(why).append(", ").append(java.time.ZonedDateTime.now()).append('\n');
		for (Map.Entry<String, String> e : values.entrySet()) sb.append(e.getKey()).append('=').append(e.getValue()).append('\n');
		Files.write(file.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
	}

	/** A folder as the declaration records it: absolute and normalised, as given (X:\ stays X:\). */
	static String path(File dir) {
		return dir.getAbsoluteFile().toPath().normalize().toString();
	}

	/** Two recorded folders are one where they name the same path, either slash, and on Windows any case. */
	static boolean samePath(String a, String b) {
		String x = a.replace('\\', '/'), y = b.replace('\\', '/');
		while (x.endsWith("/")) x = x.substring(0, x.length() - 1);
		while (y.endsWith("/")) y = y.substring(0, y.length() - 1);
		return File.separatorChar == '\\' ? x.equalsIgnoreCase(y) : x.equals(y);
	}
}
