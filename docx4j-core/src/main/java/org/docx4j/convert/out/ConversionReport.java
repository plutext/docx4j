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
package org.docx4j.convert.out;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.docx4j.openpackaging.exceptions.LimitExceededException;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.parts.DocPropsExtendedPart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What one conversion to PDF or HTML left out of the document, or drew other than as Word draws it, so far as docx4j
 * knows (CR-089 D1d): read it from the settings after the conversion ({@link AbstractConversionSettings#getReport}).
 *
 * <p>Each entry is a stable code ({@code render.element.failed}, {@code render.smartart.not_drawn},
 * {@code render.shape.bad_geometry} ..) with its detail, as the log line that reports it, and whether the content was
 * left out ({@link Entry#isLeftOut()}) or drawn approximately.  The log lines are as they were; some of them are
 * written once per JVM, the entries here once per conversion (a repeat counted, {@link Entry#getCount()}).</p>
 *
 * <p>Under {@link ErrorHandling#STRICT}, content left out stops the conversion before its output is written
 * ({@link OutputIncompleteException}); whether a code does is {@link #isFatal(String)}.</p>
 *
 * @since 17.3.8
 */
public final class ConversionReport {

	/** An element (a paragraph, a table, a content control, a drawing) whose conversion threw: written as nothing */
	public static final String ELEMENT_FAILED = "render.element.failed";

	/**
	 * A preprocess step that threw, skipped (its name and feature in the detail: {@code BookmarkMover
	 * (PP_COMMON_MOVE_BOOKMARKS): ..}), or a part the working copy couldn't take, left out of it ({@code PartialDeepCopy
	 * (PP_COMMON_DEEP_COPY), the part /word/..: ..}) (CR-089 D4).  Counted as content left out: what the step does
	 * (a bookmark placed, a page break split, borders grouped) is missing from the output, or the part is.
	 */
	public static final String PREPROCESS_FAILED = "render.preprocess.failed";

	/**
	 * An element, a preprocess step or a part left out because a walk went past its bound there (a
	 * {@link LimitExceededException} with a bound of its own, as the exception thrown or among its causes): the
	 * code reported in place of {@link #ELEMENT_FAILED} or {@link #PREPROCESS_FAILED}, with the same detail.  A walk
	 * which stops at its bound and writes what it has, without throwing, reports under this code too.
	 */
	public static final String LIMIT_EXCEEDED = "render.limit.exceeded";

	/**
	 * The conversion ran out of thread stack ({@link LimitExceededException#isStackOverflow()}): content nested or
	 * chained deeper than any bound docx4j applies.  It stops the conversion under either handling
	 * ({@link #isFatal(String)}): how much of the output it would leave out is not known.
	 */
	public static final String STACK_OVERFLOW = "render.limit.stack_overflow";

	/**
	 * The code for what an exception left out: {@link #STACK_OVERFLOW} where it, or one of its causes, is a
	 * {@code StackOverflowError} or stands for one; {@link #LIMIT_EXCEEDED} where one is a
	 * {@link LimitExceededException} with a bound of its own; otherwise the reporting point's own code.
	 *
	 * @param fallback the reporting point's code: {@link #ELEMENT_FAILED}, {@link #PREPROCESS_FAILED}
	 */
	public static String codeFor(Throwable e, String fallback) {
		if (LimitExceededException.stackOverflowIn(e) != null) return STACK_OVERFLOW;
		return LimitExceededException.in(e) != null ? LIMIT_EXCEEDED : fallback;
	}

	/**
	 * The codes that mean content left out wherever they are reported: an element, a drawing or a part of one, a
	 * diagram, a picture.  The rest mean content drawn other than as Word draws it (a fill, a line, an effect, a font,
	 * a shape drawn as its box), unless the reporting point says otherwise ({@link #leftOut}).
	 */
	private static final Set<String> LEAVE_OUT = new HashSet<>(Arrays.asList(
			ELEMENT_FAILED,
			"render.shape.child_not_drawn",   // a group's or canvas's child: a graphic frame, ink (CR-080 D9)
			"render.shape.vml_not_drawn",     // ink, an OLE shape without a picture, a host control's shell (CR-086 D6)
			"render.smartart.not_drawn",      // no ShapeDrawer, or one that doesn't draw SmartArt (CR-082 D9)
			"render.smartart.no_engine",      // drawn as its text, a list (CR-082 D9)
			"render.smartart.broken",         // its data part or cache missing or unreadable (CR-082)
			"render.wordart.content",         // WordArt left as text (CR-083 D9)
			"render.picture.missing",         // a picture whose part holds no data (CR-089 class D)
			"render.picture.linked",          // a linked picture not fetched, or whose fetch failed (CR-089 D3)
			"render.pageborder.unsupported",  // a page border not drawn: an art border, a wave (CR-101 D1; Jason 2026-12-15)
			PREPROCESS_FAILED,                // a preprocess step skipped, or a part the working copy lacks (CR-089 D4)
			LIMIT_EXCEEDED,                   // an element, step or part left out where a walk passed its bound
			STACK_OVERFLOW                    // the thread's stack ran out: no output, under either handling
	));


	/** One code, and its detail, reported in this conversion */
	public static final class Entry {

		private final String code;
		private final String detail;
		private final boolean leftOut;
		private final boolean fatal;
		private final transient Throwable cause;
		private int count = 1;

		Entry(String code, String detail, boolean leftOut, boolean fatal, Throwable cause) {
			this.code = code;
			this.detail = detail == null ? "" : detail;
			this.leftOut = leftOut;
			this.fatal = fatal;
			this.cause = cause;
		}

		/** The exception that left it out, where one did (the first, for a repeat); else null */
		public Throwable getCause() {
			return cause;
		}

		/** The stable code, as the log line's first word: {@code render.element.failed} .. */
		public String getCode() {
			return code;
		}

		/** What and where, as the log line has it; "" for none */
		public String getDetail() {
			return detail;
		}

		/** Whether the content was left out of the output (else it was drawn, but not as Word draws it) */
		public boolean isLeftOut() {
			return leftOut;
		}

		/** Whether it stops the conversion: left out, under a handling that refuses it ({@link #isFatal(String)}) */
		public boolean isFatal() {
			return fatal;
		}

		/** How many times this code and detail were reported in the conversion */
		public int getCount() {
			return count;
		}

		@Override
		public String toString() {
			return code + (detail.isEmpty() ? "" : ": " + detail) + (count > 1 ? " (" + count + " times)" : "")
					+ (leftOut ? " [left out]" : "");
		}
	}

	private static final Logger log = LoggerFactory.getLogger(ConversionReport.class);

	private final ErrorHandling handling;
	private final Map<String, Entry> entries = new LinkedHashMap<>();
	private volatile String producer;

	/** A report for one conversion under this handling (null: the JVM's, {@link ErrorHandling#fromProperties()}) */
	public ConversionReport(ErrorHandling handling) {
		this.handling = handling == null ? ErrorHandling.fromProperties() : handling;
	}

	/** The handling this conversion ran under */
	public ErrorHandling getErrorHandling() {
		return handling;
	}

	// ------------------------------------------------------------------ the document's producer

	/**
	 * The application that wrote the document, as its {@code docProps/app.xml} names it (Application, then
	 * AppVersion: {@code PHPWord}, {@code LibreOffice/24.2.0.3$Windows_X86_64 ..}, {@code Microsoft Office Word
	 * 16.0000}), or null where it names none.  As the package states it: a document can claim a producer it wasn't
	 * made by.  Set when the conversion starts.
	 *
	 * @since 17.3.8 (CR-089 phase 8: Jason, 2026-11-30, "Better for an error to finger the producer (eg "suspected
	 * cause PHPWord")")
	 */
	public String getProducer() {
		return producer;
	}

	/** For the exporter: the document's producer ({@link #producerOf}).  @since 17.3.8 */
	public void setProducer(String producer) {
		this.producer = producer;
	}

	/**
	 * Whether the producer is a suspected cause of what was left out: one is named, and it isn't Microsoft Office.  A
	 * document Word wrote that docx4j can't convert is more likely docx4j's defect than Word's; one another
	 * application wrote, more often markup Word tolerates but the schema doesn't allow (CR-089's rounds: PHPWord's
	 * {@code 112,5pt}, LibreOffice's {@code o:spt="ole_rId1"}).  @since 17.3.8
	 */
	public boolean isProducerSuspected() {
		String p = producer;
		return p != null && !p.startsWith("Microsoft");
	}

	/**
	 * The producer, as a refusal or a summary names it: {@code " (suspected cause: PHPWord, the document's producer
	 * per its docProps/app.xml)"}, {@code " (the document's producer: Microsoft Office Word 16.0000, per its
	 * docProps/app.xml)"}; "" where none is named.  @since 17.3.8
	 */
	public String producerNote() {
		String p = producer;
		if (p == null) return "";
		return isProducerSuspected()
				? " (suspected cause: " + p + ", the document's producer per its docProps/app.xml)"
				: " (the document's producer: " + p + ", per its docProps/app.xml)";
	}

	/**
	 * The producer a package names in its {@code docProps/app.xml}: Application, and AppVersion where given, at
	 * most 100 characters; null where it has no such part, the part names no application, or can't be read.  Never
	 * throws: the conversion doesn't depend on it.  @since 17.3.8
	 */
	public static String producerOf(OpcPackage pkg) {
		if (pkg == null) return null;
		try {
			DocPropsExtendedPart part = pkg.getDocPropsExtendedPart();
			if (part == null) return null;
			org.docx4j.docProps.extended.Properties props = part.getContents();
			if (props == null || props.getApplication() == null || props.getApplication().trim().isEmpty()) return null;
			String version = props.getAppVersion() == null ? "" : props.getAppVersion().trim();
			String p = props.getApplication().trim() + (version.isEmpty() ? "" : " " + version);
			return p.length() > 100 ? p.substring(0, 100) + "\u2026" : p;
		} catch (Exception | LinkageError e) {
			log.debug("docProps/app.xml not read for the producer: " + e.getMessage());
			return null;
		}
	}

	/**
	 * Whether content left out that is reported with this code stops the conversion (D1e): in 17.3.8, under
	 * {@link ErrorHandling#STRICT}, every code does.  An override by code (best-effort for SmartArt, strict for the
	 * rest, say) would be answered here, without a change to any reporting point.  Content drawn approximately never
	 * stops it (D1c).  {@link #STACK_OVERFLOW} stops it under {@link ErrorHandling#BEST_EFFORT} as well.
	 */
	public boolean isFatal(String code) {
		return handling == ErrorHandling.STRICT || STACK_OVERFLOW.equals(code);
	}

	/** Everything reported, in the order first reported */
	public synchronized List<Entry> getEntries() {
		return Collections.unmodifiableList(new ArrayList<>(entries.values()));
	}

	/** What was left out of the output */
	public synchronized List<Entry> getLeftOut() {
		List<Entry> out = new ArrayList<>();
		for (Entry e : entries.values()) {
			if (e.leftOut) out.add(e);
		}
		return Collections.unmodifiableList(out);
	}

	/** Whether nothing was left out (content drawn approximately aside) */
	public boolean isComplete() {
		return getLeftOut().isEmpty();
	}

	/** The first entry that stops the conversion, or null */
	public synchronized Entry getFirstFatal() {
		for (Entry e : entries.values()) {
			if (e.fatal) return e;
		}
		return null;
	}

	/**
	 * Throws where something left out stops the conversion: called by the exporter when its output is complete but
	 * not yet written.
	 *
	 * @throws OutputIncompleteException for the first such entry
	 */
	public void checkComplete() {
		Entry e = getFirstFatal();
		if (e != null) throw new OutputIncompleteException(e, e.cause, producerNote());
	}

	/** Adds an entry, or counts a repeat; returns it */
	public Entry add(String code, String detail, boolean leftOut) {
		return add(code, detail, leftOut, null);
	}

	/** As {@link #add(String, String, boolean)}, with the exception that left it out */
	public synchronized Entry add(String code, String detail, boolean leftOut, Throwable cause) {
		String key = code + '\u0000' + (detail == null ? "" : detail) + '\u0000' + leftOut;
		Entry e = entries.get(key);
		if (e != null) {
			e.count++;
			return e;
		}
		e = new Entry(code, detail, leftOut, leftOut && isFatal(code), cause);
		entries.put(key, e);
		return e;
	}

	@Override
	public synchronized String toString() {
		return "ConversionReport[" + handling + (producer == null ? "" : ", producer " + producer) + ", "
				+ entries.values() + "]";
	}

	// ------------------------------------------------------------------ the reporting points

	private static final ThreadLocal<ConversionReport> CURRENT = new ThreadLocal<>();

	/** The report of the conversion running on this thread, or null outside one */
	public static ConversionReport current() {
		return CURRENT.get();
	}

	/**
	 * Reports a code where the conversion running on this thread has a report; nothing otherwise (a drawing made
	 * outside a conversion).  Whether it means content left out is the code's ({@link #LEAVE_OUT}).  The caller logs
	 * it as before: this adds it to the report alone.
	 */
	public static void report(String code, String detail) {
		ConversionReport r = CURRENT.get();
		if (r != null) r.add(code, detail, LEAVE_OUT.contains(code));
	}

	/** As {@link #report}, for content left out whatever the code (a drawing whose drawing threw, left out) */
	public static void leftOut(String code, String detail) {
		leftOut(code, detail, null);
	}

	/** As {@link #leftOut(String, String)}, with the exception that left it out */
	public static void leftOut(String code, String detail, Throwable cause) {
		ConversionReport r = CURRENT.get();
		if (r != null) r.add(code, detail, true, cause);
	}

	/**
	 * A reporting point's log line and its report in one: logs {@code code + ": " + detail} at WARN on the caller's
	 * logger, as the reporting points always have, and {@link #report}s it.
	 */
	public static void warn(org.slf4j.Logger log, String code, String detail) {
		log.warn(code + ": " + detail);
		report(code, detail);
	}

	/** As {@link #warn(org.slf4j.Logger, String, String)}, with the exception logged */
	public static void warn(org.slf4j.Logger log, String code, String detail, Throwable t) {
		log.warn(code + ": " + detail, t);
		report(code, detail);
	}

	/** As {@link #warn(org.slf4j.Logger, String, String)}, for content left out whatever the code ({@link #leftOut}) */
	public static void warnLeftOut(org.slf4j.Logger log, String code, String detail) {
		log.warn(code + ": " + detail);
		leftOut(code, detail);
	}

	/** As {@link #warn(org.slf4j.Logger, String, String, Throwable)}, for content left out whatever the code: a
	 *  drawing whose drawing threw, not drawn ({@link #leftOut}) */
	public static void warnLeftOut(org.slf4j.Logger log, String code, String detail, Throwable t) {
		log.warn(code + ": " + detail, t);
		leftOut(code, detail, t);
	}

	/** Whether a code reported with {@link #report} means content left out */
	public static boolean leavesOut(String code) {
		return LEAVE_OUT.contains(code);
	}

	/** The binding of a report to the thread running its conversion; closing it restores the one before */
	public static final class Binding implements AutoCloseable {
		private final ConversionReport previous;
		private Binding(ConversionReport previous) {
			this.previous = previous;
		}
		@Override
		public void close() {
			if (previous == null) CURRENT.remove();
			else CURRENT.set(previous);
		}
	}

	/** For an exporter: makes this the report the reporting points on this thread add to, until the binding closes */
	public Binding bind() {
		Binding b = new Binding(CURRENT.get());
		CURRENT.set(this);
		return b;
	}
}
