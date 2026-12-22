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


package org.docx4j.diff;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import javax.xml.transform.stream.StreamResult;

import org.docx4j.XmlUtils;
import org.docx4j.jaxb.McLoadMode;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Body;
import org.docx4j.wml.Document;

/**
 * Compares two docx files from the command line, writing the redline as a third: the newer document with its body
 * replaced by the comparison's, holding the changes from the older (insertions, deletions and, with moves on, moves),
 * and the parts the changes need from either document ({@link Differencer#addComposedParts}).  Accepting every change
 * gives the newer document, and rejecting every change the older.
 * <pre>
 * java -cp docx4j-bundle-&lt;version&gt;.jar org.docx4j.diff.Compare [options] older.docx newer.docx redline.docx
 * java -cp docx4j-bundle-&lt;version&gt;.jar org.docx4j.diff.Compare [options] --batch
 * </pre>
 * With {@code --batch}, it compares pair after pair in one process: each line read from standard input is one pair,
 * its older, newer and output paths separated by tabs, and for each it writes one status line to standard output,
 * flushed: {@code ok}, the output path and the milliseconds the comparison took, or {@code error}, the output path
 * (or the line, where it isn't three paths) and why, separated by tabs.  A pair that fails doesn't end the process.
 * Error details go to standard error, and so does anything else written to standard output while comparing, so that
 * standard output holds nothing but the status lines.
 * <p>
 * Exit status: 0 when every comparison was written; 1 when one failed; 2 for options it doesn't understand.
 * <p>
 * Each comparison is as {@code docx4j-samples-docx-diffx}' CompareDocuments makes one: both documents loaded with
 * {@code mc:AlternateContent} preserved, {@link Differencer#diff(Body, Body, javax.xml.transform.Result, String,
 * Calendar, org.docx4j.openpackaging.parts.relationships.RelationshipsPart,
 * org.docx4j.openpackaging.parts.relationships.RelationshipsPart)} of their bodies, then the composed parts added.
 * Moves and the target are docx4j.properties' ({@code docx4j.diff.compareMoves}, {@code docx4j.diff.target}) unless
 * given here.  The change ids of every redline start from 1, in batch as in a process of its own, so a pair's redline
 * is the same either way.
 *
 * @since 17.3.10
 */
public final class Compare {

	/** Exit status: every comparison written */
	static final int OK = 0;

	/** Exit status: a comparison failed (in batch, one or more; the others were written) */
	static final int FAILED = 1;

	/** Exit status: options or arguments not understood */
	static final int USAGE = 2;

	static final String USAGE_TEXT = String.join(System.lineSeparator(),
			"usage: java -cp docx4j-bundle.jar org.docx4j.diff.Compare [options] older.docx newer.docx redline.docx",
			"       java -cp docx4j-bundle.jar org.docx4j.diff.Compare [options] --batch",
			"",
			"Writes redline.docx: newer.docx with its changes from older.docx tracked.",
			"",
			"options:",
			"  --target windows|mac  whose Compare the redline follows: Word for Windows (the default) or Word for Mac",
			"  --moves, --no-moves   whether moved text is marked as a move (the default) or as a deletion and an insertion",
			"  --author NAME         the changes' author (default: docx4j)",
			"  --date WHEN           the changes' date: now, or an ISO 8601 date and time such as 2026-12-22T09:00:00Z",
			"                        (default: a fixed date, so that the same pair gives the same redline)",
			"  --batch               compare pairs read from standard input, one per line: older, newer and output",
			"                        paths separated by tabs; one status line per pair on standard output:",
			"                        ok<TAB>output<TAB>milliseconds, or error<TAB>output<TAB>reason",
			"  --help                this text",
			"",
			"Without --target or --moves, docx4j.properties' docx4j.diff.target and docx4j.diff.compareMoves apply.",
			"Exit status: 0 when every redline was written, 1 when a comparison failed, 2 for bad options.");

	private Compare() {
	}

	public static void main(String[] args) {
		PrintStream statusLines = System.out;
		// Whatever docx4j or a library writes to standard output goes to standard error, never among the status lines
		System.setOut(System.err);
		int status = run(args, System.in, statusLines, System.err);
		statusLines.flush();
		System.exit(status);
	}

	/**
	 * What {@link #main} does, with its streams given, returning the exit status.
	 *
	 * @param in    the pairs, with {@code --batch}
	 * @param out   the status lines (with {@code --batch}) and {@code --help}
	 * @param err   errors
	 */
	static int run(String[] args, InputStream in, PrintStream out, PrintStream err) {
		Options options;
		try {
			options = Options.parse(args);
		} catch (IllegalArgumentException e) {
			err.println("docx4j compare: " + e.getMessage());
			err.println(USAGE_TEXT);
			return USAGE;
		}
		if (options.help) {
			out.println(USAGE_TEXT);
			return OK;
		}
		if (options.batch) return batch(options, in, out, err);
		try {
			compare(options, options.older, options.newer, options.output);
			return OK;
		} catch (Throwable t) {
			err.println("docx4j compare: " + options.output + " not written: " + reason(t));
			t.printStackTrace(err);
			return FAILED;
		}
	}

	private static int batch(Options options, InputStream in, PrintStream out, PrintStream err) {
		int failures = 0;
		try (BufferedReader pairs = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line; (line = pairs.readLine()) != null; ) {
				if (line.trim().isEmpty()) continue;
				String[] paths = line.split("\t", -1);
				if (paths.length != 3 || paths[0].isEmpty() || paths[1].isEmpty() || paths[2].isEmpty()) {
					failures++;
					out.println("error\t" + oneLine(line) + "\texpected the older, newer and output paths, separated by tabs");
					out.flush();
					continue;
				}
				long start = System.nanoTime();
				try {
					compare(options, new File(paths[0]), new File(paths[1]), new File(paths[2]));
					out.println("ok\t" + paths[2] + "\t" + (System.nanoTime() - start) / 1000000L);
				} catch (Throwable t) {
					failures++;
					out.println("error\t" + paths[2] + "\t" + reason(t));
					err.println("docx4j compare: " + paths[2] + " not written: " + reason(t));
					t.printStackTrace(err);
				}
				out.flush();
			}
		} catch (IOException e) {
			err.println("docx4j compare: reading the pairs failed: " + reason(e));
			return FAILED;
		}
		return failures == 0 ? OK : FAILED;
	}

	/**
	 * Compares one pair and writes its redline: to a temporary file beside the output, then renamed to it, so that
	 * the output path never holds part of a redline.
	 */
	static void compare(Options options, File older, File newer, File output) throws Exception {
		// The change ids (w:ins, w:del, moves) come from a counter shared by all comparisons: each redline starts from
		// 1, as it would in a process of its own
		Differencer.nextId = 0;

		WordprocessingMLPackage newerPackage = WordprocessingMLPackage.load(newer, McLoadMode.PRESERVE);
		WordprocessingMLPackage olderPackage = WordprocessingMLPackage.load(older, McLoadMode.PRESERVE);
		Document newerDocument = newerPackage.getMainDocumentPart().getJaxbElement();
		Body newerBody = newerDocument.getBody();
		Body olderBody = olderPackage.getMainDocumentPart().getJaxbElement().getBody();

		Differencer differencer = new Differencer();
		if (options.target != null) differencer.setCompareTarget(options.target);
		if (options.moves != null) differencer.setCompareMoves(options.moves);
		differencer.setRelsDiffIdentifier("");
		StringWriter redline = new StringWriter();
		differencer.diff(newerBody, olderBody, new StreamResult(redline), options.author, options.date,
				newerPackage.getMainDocumentPart().getRelationshipsPart(),
				olderPackage.getMainDocumentPart().getRelationshipsPart());

		newerDocument.setBody((Body) XmlUtils.unwrap(XmlUtils.unmarshalString(redline.toString())));
		differencer.addComposedParts(newerPackage);

		File target = output.getAbsoluteFile();
		File folder = target.getParentFile();
		if (folder == null || !folder.isDirectory()) throw new IOException("no folder " + folder);
		File part = File.createTempFile(target.getName() + ".", ".part", folder);
		try {
			newerPackage.save(part);
			try {
				Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(part.toPath());
		}
	}

	/** Why a comparison failed, on one line */
	private static String reason(Throwable t) {
		List<String> why = new ArrayList<>();
		for (Throwable c = t; c != null && why.size() < 4; c = c.getCause() == c ? null : c.getCause()) {
			String m = c.getMessage();
			why.add(m == null || m.trim().isEmpty() ? c.getClass().getName() : c.getClass().getSimpleName() + ": " + m);
		}
		return oneLine(String.join(" <- ", why));
	}

	private static String oneLine(String s) {
		return s.replaceAll("[\\t\\r\\n]+", " ").trim();
	}

	/** The command line's options */
	static final class Options {

		CompareTarget target;    // null: docx4j.properties'
		Boolean moves;           // null: docx4j.properties'
		String author = "docx4j";
		Calendar date;           // null: Differencer's fixed date
		boolean batch;
		boolean help;
		File older, newer, output;

		static Options parse(String[] args) {
			Options o = new Options();
			List<String> paths = new ArrayList<>();
			for (int i = 0; i < args.length; i++) {
				String arg = args[i];
				String value = null;
				int eq = arg.indexOf('=');
				if (arg.startsWith("--") && eq > 0) {
					value = arg.substring(eq + 1);
					arg = arg.substring(0, eq);
				}
				switch (arg) {
				case "--target": {
					String v = value != null ? value : next(args, ++i, arg);
					if ("windows".equalsIgnoreCase(v)) o.target = CompareTarget.WINDOWS;
					else if ("mac".equalsIgnoreCase(v)) o.target = CompareTarget.MAC;
					else throw new IllegalArgumentException("--target is windows or mac, not " + v);
					break;
				}
				case "--moves":
					noValue(arg, value);
					o.moves = Boolean.TRUE;
					break;
				case "--no-moves":
					noValue(arg, value);
					o.moves = Boolean.FALSE;
					break;
				case "--author":
					o.author = value != null ? value : next(args, ++i, arg);
					break;
				case "--date":
					o.date = date(value != null ? value : next(args, ++i, arg));
					break;
				case "--batch":
					noValue(arg, value);
					o.batch = true;
					break;
				case "--help":
				case "-h":
					o.help = true;
					break;
				default:
					if (arg.startsWith("-") && arg.length() > 1) throw new IllegalArgumentException("unknown option " + args[i]);
					paths.add(args[i]);
				}
			}
			if (o.help) return o;
			if (o.batch) {
				if (!paths.isEmpty()) throw new IllegalArgumentException("--batch reads its pairs from standard input, not " + paths);
			} else if (paths.size() != 3) {
				throw new IllegalArgumentException("expected older.docx newer.docx redline.docx, given " + paths.size() + " paths");
			} else {
				o.older = new File(paths.get(0));
				o.newer = new File(paths.get(1));
				o.output = new File(paths.get(2));
			}
			return o;
		}

		private static String next(String[] args, int i, String option) {
			if (i >= args.length) throw new IllegalArgumentException(option + " needs a value");
			return args[i];
		}

		private static void noValue(String option, String value) {
			if (value != null) throw new IllegalArgumentException(option + " takes no value");
		}

		/** now, or an ISO 8601 date and time with its offset (2026-12-22T09:00:00Z) or without (this machine's zone) */
		private static Calendar date(String value) {
			if ("now".equalsIgnoreCase(value)) return Calendar.getInstance();
			try {
				return java.util.GregorianCalendar.from(java.time.OffsetDateTime.parse(value).toZonedDateTime());
			} catch (java.time.format.DateTimeParseException e) {
				try {
					return java.util.GregorianCalendar.from(java.time.LocalDateTime.parse(value).atZone(java.time.ZoneId.systemDefault()));
				} catch (java.time.format.DateTimeParseException e2) {
					throw new IllegalArgumentException("--date is now or an ISO 8601 date and time, not " + value);
				}
			}
		}
	}
}
