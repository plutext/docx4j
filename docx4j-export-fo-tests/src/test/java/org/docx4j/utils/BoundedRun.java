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
package org.docx4j.utils;

import static org.junit.Assert.fail;

import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

/**
 * Runs a piece of a test on a thread of its own, with a fixed stack and a time limit, and reports what became of it:
 * a value, a Throwable (a StackOverflowError included), or no answer in time.
 *
 * <p>For tests of deep or long input: a walk that overflows the stack, or does exponential work, fails the test with
 * a message saying so, where it would otherwise be an Error in the test's own thread (which JUnit reports, but which
 * may leave a class half-initialised for the tests after it in the same JVM) or a fork that never ends.</p>
 *
 * <p>The stack is {@link #STACK_BYTES}, the JVM's default thread stack (-Xss1m), whatever the surefire fork's own
 * settings, so a depth found to overflow here overflows in a caller's ordinary thread. docx4j-core-tests' forks run
 * C1 only (coretests.argLine), whose frames differ in size from C2's: a test's input should go well past the depth
 * where its walk overflows (5 to 10 times), so that it fails without its fix under either compiler.</p>
 *
 * <p>A run that times out is interrupted and left behind: its thread is a daemon, so the fork still exits.</p>
 *
 * <p>A copy of this class is in docx4j-core-tests (on which this module does not depend), tested there; keep the two
 * alike.</p>
 */
public final class BoundedRun {

	/** The stack a run gets: 1 MB, the JVM's default thread stack on 64-bit Linux, macOS and Windows. */
	public static final long STACK_BYTES = 1L << 20;

	/** A time limit for a run whose input is meant to finish quickly (seconds at most, C1 only). */
	public static final long DEFAULT_TIMEOUT_MS = 60_000;

	private BoundedRun() {
	}

	/**
	 * What became of a run: exactly one of a value (possibly null), a Throwable, or a time-out.
	 */
	public static final class Outcome<T> {

		private final String what;
		private final T value;
		private final Throwable thrown;
		private final boolean timedOut;
		private final StackTraceElement[] stackAtTimeOut;
		private final long millis;

		private Outcome(String what, T value, Throwable thrown, boolean timedOut, StackTraceElement[] stackAtTimeOut,
				long millis) {
			this.what = what;
			this.value = value;
			this.thrown = thrown;
			this.timedOut = timedOut;
			this.stackAtTimeOut = stackAtTimeOut;
			this.millis = millis;
		}

		/** The value the run returned (null if it threw or timed out). */
		public T value() {
			return value;
		}

		/** What the run threw (null if it returned or timed out). */
		public Throwable thrown() {
			return thrown;
		}

		/** True if the run gave no answer in time. */
		public boolean timedOut() {
			return timedOut;
		}

		/** How long the run took, or how long it was given if it timed out. */
		public long millis() {
			return millis;
		}

		/** True if a StackOverflowError is what the run threw, or is among its causes. */
		public boolean overflowed() {
			return inChain(thrown, StackOverflowError.class) != null;
		}

		/** A sentence saying what became of the run, for a failure message. */
		public String describe() {
			if (timedOut) {
				return what + ": no answer in " + millis + " ms; it was at" + frames(stackAtTimeOut, 12);
			}
			if (thrown == null) {
				return what + ": returned in " + millis + " ms";
			}
			StackOverflowError soe = inChain(thrown, StackOverflowError.class);
			if (soe != null) {
				return what + ": StackOverflowError" + (soe == thrown ? "" : " (as the cause of " + thrown + ")")
						+ " after " + millis + " ms; its top frames:" + frames(soe.getStackTrace(), 12);
			}
			return what + ": threw " + thrown + " after " + millis + " ms";
		}
	}

	/**
	 * Runs task on a fresh thread with a {@link #STACK_BYTES} stack and waits for it, up to timeoutMillis.
	 */
	public static <T> Outcome<T> run(String what, Callable<T> task, long timeoutMillis) {
		final Object[] value = new Object[1];
		final Throwable[] thrown = new Throwable[1];
		Runnable body = () -> {
			try {
				value[0] = task.call();
			} catch (Throwable t) {
				thrown[0] = t;
			}
		};
		Thread thread = new Thread(null, body, "BoundedRun: " + what, STACK_BYTES);
		thread.setDaemon(true);
		thread.setContextClassLoader(Thread.currentThread().getContextClassLoader());
		long start = System.nanoTime();
		thread.start();
		try {
			thread.join(timeoutMillis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new AssertionError(what + ": the test thread was interrupted", e);
		}
		long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
		if (thread.isAlive()) {
			StackTraceElement[] at = thread.getStackTrace();
			thread.interrupt();
			return new Outcome<>(what, null, null, true, at, timeoutMillis);
		}
		// join() is a happens-before edge: the worker's writes are visible here
		@SuppressWarnings("unchecked")
		T t = (T) value[0];
		return new Outcome<>(what, t, thrown[0], false, null, millis);
	}

	/**
	 * Runs task as {@link #run} does and asserts that it returned: no Throwable (a StackOverflowError least of all)
	 * and no time-out. An AssertionError the task itself threw is rethrown as it is.
	 *
	 * @return the task's value
	 */
	public static <T> T completes(String what, Callable<T> task, long timeoutMillis) {
		Outcome<T> outcome = run(what, task, timeoutMillis);
		if (outcome.thrown() instanceof AssertionError) {
			throw (AssertionError) outcome.thrown();
		}
		if (outcome.timedOut() || outcome.thrown() != null) {
			AssertionError e = new AssertionError(outcome.describe());
			if (outcome.thrown() != null) {
				e.initCause(outcome.thrown());
			}
			throw e;
		}
		return outcome.value();
	}

	/**
	 * Runs task as {@link #run} does and asserts that it threw an exception of the expected class (or a subclass), in
	 * time, with no StackOverflowError among its causes: the walk's own bound fired, not an overflow, nor an overflow
	 * caught and wrapped.
	 *
	 * @return the exception, for the test's further checks (its message, say)
	 */
	public static <E extends Throwable> E fails(String what, Class<E> expected, Callable<?> task, long timeoutMillis) {
		Outcome<?> outcome = run(what, task, timeoutMillis);
		Throwable t = outcome.thrown();
		if (t instanceof AssertionError && !expected.isInstance(t)) {
			throw (AssertionError) t;
		}
		if (outcome.timedOut() || t == null || !expected.isInstance(t) || outcome.overflowed()) {
			AssertionError e = new AssertionError("expected " + expected.getName() + "; " + outcome.describe());
			if (t != null) {
				e.initCause(t);
			}
			throw e;
		}
		return expected.cast(t);
	}

	/**
	 * The first Throwable of the given class in t's cause chain (t itself included), or null.
	 */
	public static <E extends Throwable> E inChain(Throwable t, Class<E> c) {
		int guard = 0;
		for (Throwable x = t; x != null && guard < 64; x = x.getCause(), guard++) {
			if (c.isInstance(x)) {
				return c.cast(x);
			}
			if (x.getCause() == x) {
				break;
			}
		}
		return null;
	}

	/**
	 * Fails if t, or any of its causes, is a StackOverflowError.
	 */
	public static void assertNoOverflow(String what, Throwable t) {
		StackOverflowError soe = inChain(t, StackOverflowError.class);
		if (soe != null) {
			fail(what + ": a StackOverflowError among the causes of " + t + "; its top frames:"
					+ frames(soe.getStackTrace(), 12));
		}
	}

	private static String frames(StackTraceElement[] stack, int n) {
		StringBuilder sb = new StringBuilder();
		if (stack == null) {
			return " (no stack)";
		}
		for (int i = 0; i < stack.length && i < n; i++) {
			sb.append("\n\tat ").append(stack[i]);
		}
		return sb.toString();
	}
}
