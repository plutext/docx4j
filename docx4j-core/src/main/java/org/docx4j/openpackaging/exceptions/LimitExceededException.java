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
package org.docx4j.openpackaging.exceptions;

/**
 * A walk docx4j makes through a package (along its relationships, a chain of styles, nested content, references from
 * one element to another) went past its bound, and was stopped there: the package nests or chains deeper than docx4j
 * follows.  The message names the walk and its bound.
 *
 * <p>A walk with a bound of its own throws it with that bound ({@link #LimitExceededException(String, long)}):</p>
 * <pre>
 * if (depth &gt; MAX_DEPTH) throw new LimitExceededException("the chain of conditions from " + id, MAX_DEPTH);
 * </pre>
 *
 * <p>Where a walk has no bound of its own and ran out of thread stack instead, the entry points (a load, a save, a
 * conversion and its preprocessing, a field update, a bind) throw it in place of the {@code StackOverflowError}
 * ({@link #stackOverflow(String, StackOverflowError)}), which is its cause: {@link #isStackOverflow()}.  A part whose
 * unmarshal ran out of stack is unreadable from then on: its {@code getContents()} throws a
 * {@code Docx4JException} with this as its cause, and a save writes its bytes as they were loaded.</p>
 *
 * <p>In a conversion to PDF or HTML it is reported under the code {@code render.limit.exceeded} (the element, step or
 * part left out under best-effort error handling; no output under strict), or, for the stack,
 * {@code render.limit.stack_overflow}, which gives no output under either handling: see
 * {@code org.docx4j.convert.out.ConversionReport}.</p>
 *
 * <p>Unchecked, since a walk can be reached from methods which declare no exception.</p>
 *
 * @since 17.3.8
 */
@SuppressWarnings("serial")
public class LimitExceededException extends Docx4JRuntimeException implements FlawedPackage {

	/** {@link #getLimit()} where the bound is not a count: the thread's stack */
	public static final long NO_COUNT = -1;

	private final String walk;
	private final long limit;
	private final boolean stackOverflow;

	/**
	 * A walk went past its own bound.
	 *
	 * @param walk what was being followed, as the message is to name it: "the chain of conditions from c12",
	 *             "nested field instructions in /word/document.xml"
	 * @param limit the bound: the depth or length docx4j follows
	 */
	public LimitExceededException(String walk, long limit) {
		this(walk, limit, null);
	}

	/**
	 * As {@link #LimitExceededException(String, long)}, with more for the message: where the walk was when it
	 * stopped, or what to do about it.
	 */
	public LimitExceededException(String walk, long limit, String detail) {
		super(walk + ": deeper or longer than the limit of " + limit
				+ (detail == null || detail.isEmpty() ? "" : "; " + detail));
		this.walk = walk;
		this.limit = limit;
		this.stackOverflow = false;
	}

	private LimitExceededException(String walk, StackOverflowError cause) {
		super(walk + ": nested or chained too deeply for the thread's stack (a StackOverflowError" + topFrame(cause)
				+ ")", cause);
		this.walk = walk;
		this.limit = NO_COUNT;
		this.stackOverflow = true;
	}

	/**
	 * For an entry point: the exception to throw in place of a {@code StackOverflowError} caught there.  The entry
	 * point must be shallow (the caller's own frames, a few of docx4j's), so that the stack has unwound when this is
	 * made.
	 *
	 * @param walk what was running: "loading the package", "converting the package"
	 * @param cause the error, kept as the cause
	 */
	public static LimitExceededException stackOverflow(String walk, StackOverflowError cause) {
		return new LimitExceededException(walk, cause);
	}

	/** What was being followed, as given */
	public String getWalk() {
		return walk;
	}

	/** The bound that was passed; {@link #NO_COUNT} where it was the thread's stack */
	public long getLimit() {
		return limit;
	}

	/** Whether this stands for a {@code StackOverflowError} (its cause), not a walk's own bound */
	public boolean isStackOverflow() {
		return stackOverflow;
	}

	/**
	 * The first LimitExceededException among t and its causes, or null.
	 */
	public static LimitExceededException in(Throwable t) {
		int guard = 0;
		for (Throwable x = t; x != null && guard < 64; x = x.getCause(), guard++) {
			if (x instanceof LimitExceededException) return (LimitExceededException) x;
			if (x.getCause() == x) break;
		}
		return null;
	}

	/**
	 * The first StackOverflowError among t and its causes, or null: one thrown as it is, or one already wrapped
	 * (in this exception, or by a library that catches Throwable).
	 */
	public static StackOverflowError stackOverflowIn(Throwable t) {
		int guard = 0;
		for (Throwable x = t; x != null && guard < 64; x = x.getCause(), guard++) {
			if (x instanceof StackOverflowError) return (StackOverflowError) x;
			if (x.getCause() == x) break;
		}
		return null;
	}

	/** Where the recursion was: the error's top frame, as " in a.b.C.method"; "" where it has no trace */
	private static String topFrame(StackOverflowError e) {
		StackTraceElement[] st = e == null ? null : e.getStackTrace();
		if (st == null || st.length == 0) return "";
		return " in " + st[0].getClassName() + "." + st[0].getMethodName();
	}
}
