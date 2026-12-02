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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.docx4j.Docx4J;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.PresentationMLPackage;

/**
 * Lists what a load and save of each package in a directory writes, for comparing two builds of docx4j: run it once
 * on each build's class path, and diff the two listings.  Not a test.
 *
 * <p>For each .docx, .docm, .dotx, .pptx, .xlsx (and so on) under the directory, by name, one line per zip entry of
 * the saved package, in the order written: the file, {@code zip}, the entry's number, its name, its length and the
 * SHA-256 of its bytes (its first 8 bytes).  Then the package's clone, saved ({@code clone}: {@code as zip} where it
 * is entry for entry what the save wrote; else the number of entries and a digest of their names, lengths and
 * bytes in order, and a line per entry), and one line each for its Flat OPC XML ({@code flat}: length and digest), for
 * that Flat OPC XML loaded and saved ({@code flat-in}), and for a presentation, its first slide alone
 * ({@code slide}).  Each of those is done twice, and where the two differ (something in the output is made afresh
 * each time) the line says {@code UNSTABLE} in place of a digest.  A step which throws is a line saying so
 * ({@code ERROR}, the exception's class and message), so that a difference in what fails shows as well.</p>
 *
 * <pre>
 * java -cp &lt;test classes&gt;:&lt;class path of the build&gt; org.docx4j.openpackaging.io3.LoadSaveListing &lt;directory&gt; &lt;listing.tsv&gt;
 * </pre>
 */
public class LoadSaveListing {

	private static final String[] EXTENSIONS = { ".docx", ".docm", ".dotx", ".dotm", ".pptx", ".pptm", ".potx", ".ppsx",
			".xlsx", ".xlsm", ".xltx" };

	public static void main(String[] args) throws Exception {
		if (args.length != 2) {
			System.err.println("usage: LoadSaveListing <directory of packages> <listing to write>");
			System.exit(2);
		}
		quiet();
		List<File> files = new ArrayList<File>();
		collect(new File(args[0]), files);
		Collections.sort(files);
		int failed = 0;
		try (PrintWriter out = new PrintWriter(args[1], "UTF-8")) {
			String root = new File(args[0]).getAbsolutePath();
			for (File f : files) {
				String name = f.getAbsolutePath().substring(root.length() + 1);
				failed += list(name, f, out);
				out.flush();
			}
		}
		System.out.println(files.size() + " packages listed to " + args[1] + "; " + failed + " step(s) threw");
	}

	private static void collect(File dir, List<File> files) {
		File[] children = dir.listFiles();
		if (children == null) return;
		for (File c : children) {
			if (c.isDirectory()) {
				collect(c, files);
			} else {
				String n = c.getName().toLowerCase(Locale.ROOT);
				for (String e : EXTENSIONS) {
					if (n.endsWith(e) && !n.startsWith("~$")) {
						files.add(c);
						break;
					}
				}
			}
		}
	}

	/** Logging off, where the logger is logback: the listing is the output */
	private static void quiet() {
		try {
			Object factory = org.slf4j.LoggerFactory.getILoggerFactory();
			if (factory instanceof ch.qos.logback.classic.LoggerContext) {
				for (ch.qos.logback.classic.Logger logger : ((ch.qos.logback.classic.LoggerContext) factory).getLoggerList()) {
					logger.setLevel(org.slf4j.Logger.ROOT_LOGGER_NAME.equals(logger.getName())
							? ch.qos.logback.classic.Level.OFF : null); // each as the root: off
				}
			}
		} catch (Throwable t) {
			// another logger: as it is configured
		}
	}

	private static int list(String name, File f, PrintWriter out) {
		int failed = 0;
		OpcPackage pkg = null;
		byte[] saved = null;
		try {
			pkg = OpcPackage.load(f);
			saved = save(pkg, Docx4J.FLAG_SAVE_ZIP_FILE);
			entries(name, "zip", saved, out);
		} catch (Throwable t) {
			out.println(name + "\tzip\tERROR\t" + say(t));
			return 1;
		}
		try {
			byte[] clone = save(pkg.clone(), Docx4J.FLAG_SAVE_ZIP_FILE);
			if (digest(clone).equals(digest(saved))) {
				out.println(name + "\tclone\tas zip");
			} else {
				out.println(name + "\tclone\t" + stable(digest(clone), digest(save(pkg.clone(), Docx4J.FLAG_SAVE_ZIP_FILE))));
				entries(name, "clone", clone, out);
			}
		} catch (Throwable t) {
			out.println(name + "\tclone\tERROR\t" + say(t));
			failed++;
		}
		try {
			byte[] flat = save(pkg, Docx4J.FLAG_SAVE_FLAT_XML);
			out.println(name + "\tflat\t" + stable(flat.length + "\t" + sha(flat),
					flat.length + "\t" + sha(save(pkg, Docx4J.FLAG_SAVE_FLAT_XML))));
			OpcPackage in = OpcPackage.load(new ByteArrayInputStream(flat));
			OpcPackage again = OpcPackage.load(new ByteArrayInputStream(flat));
			out.println(name + "\tflat-in\t" + stable(digest(save(in, Docx4J.FLAG_SAVE_ZIP_FILE)),
					digest(save(again, Docx4J.FLAG_SAVE_ZIP_FILE))));
		} catch (Throwable t) {
			out.println(name + "\tflat\tERROR\t" + say(t));
			failed++;
		}
		if (pkg instanceof PresentationMLPackage) {
			try {
				PresentationMLPackage one = ((PresentationMLPackage) pkg).partialClone(new int[] { 0 });
				PresentationMLPackage again = ((PresentationMLPackage) pkg).partialClone(new int[] { 0 });
				out.println(name + "\tslide\t" + stable(digest(save(one, Docx4J.FLAG_SAVE_ZIP_FILE)),
						digest(save(again, Docx4J.FLAG_SAVE_ZIP_FILE))));
			} catch (Throwable t) {
				out.println(name + "\tslide\tERROR\t" + say(t));
				failed++;
			}
		}
		return failed;
	}

	/** One line per entry of a saved package, in the order written: its number, name, length and digest */
	private static void entries(String name, String step, byte[] zipped, PrintWriter out) throws Exception {
		int i = 0;
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipped))) {
			for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
				byte[] bytes = zip.readAllBytes();
				out.println(name + "\t" + step + "\t" + (i++) + "\t" + e.getName() + "\t" + bytes.length + "\t" + sha(bytes));
			}
		}
	}

	/**
	 * The digest, where doing the step twice gives it twice; else the number of entries (or the length) and
	 * {@code UNSTABLE}: something in the output is made afresh each time (a generated name, an id, a time), so its
	 * digest says nothing between two builds.
	 */
	private static String stable(String once, String twice) {
		return once.equals(twice) ? once : once.substring(0, once.indexOf('\t')) + "\tUNSTABLE";
	}

	private static byte[] save(OpcPackage pkg, int flags) throws Exception {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		pkg.save(bytes, flags);
		return bytes.toByteArray();
	}

	/** The number of entries, and a digest of every entry's name, length and bytes in the order written */
	private static String digest(byte[] zipped) throws Exception {
		MessageDigest all = MessageDigest.getInstance("SHA-256");
		int n = 0;
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipped))) {
			for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
				byte[] bytes = zip.readAllBytes();
				all.update((e.getName() + "\n" + bytes.length + "\n").getBytes(StandardCharsets.UTF_8));
				all.update(bytes);
				n++;
			}
		}
		return n + "\t" + hex(all.digest());
	}

	private static String sha(byte[] bytes) throws Exception {
		return hex(MessageDigest.getInstance("SHA-256").digest(bytes));
	}

	private static String hex(byte[] digest) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < 8; i++) sb.append(String.format("%02x", digest[i]));
		return sb.toString();
	}

	private static String say(Throwable t) {
		Throwable deepest = t;
		for (int i = 0; i < 64 && deepest.getCause() != null && deepest.getCause() != deepest; i++) deepest = deepest.getCause();
		String s = t.getClass().getName() + ": " + t.getMessage()
				+ (deepest == t ? "" : " / " + deepest.getClass().getName() + ": " + deepest.getMessage());
		return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
	}
}
