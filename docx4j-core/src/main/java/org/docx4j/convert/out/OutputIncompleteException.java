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

import org.docx4j.openpackaging.exceptions.Docx4JRuntimeException;

/**
 * Why a conversion under {@link ErrorHandling#STRICT} gave no output: the first thing docx4j left out
 * ({@link #getEntry()}).  The conversion's report ({@link AbstractConversionSettings#getReport}) holds the rest.
 * {@code Docx4J.toFO} and {@code toHTML} throw it as the cause of their {@code Docx4JException}, with its message.
 *
 * @since 17.3.8 (CR-089 D1)
 */
@SuppressWarnings("serial")
public class OutputIncompleteException extends Docx4JRuntimeException {

	private final transient ConversionReport.Entry entry;

	/**
	 * The first thing left out, and the exception that left it out; the message ends with the document's producer
	 * where the conversion on this thread names one ({@link ConversionReport#producerNote()}, CR-089 phase 8).
	 */
	public OutputIncompleteException(ConversionReport.Entry entry, Throwable cause) {
		this(entry, cause, noteOfCurrent());
	}

	private static String noteOfCurrent() {
		ConversionReport r = ConversionReport.current();
		return r == null ? "" : r.producerNote();
	}

	/**
	 * As {@link #OutputIncompleteException(ConversionReport.Entry, Throwable)}, its message ending with the document's
	 * producer ({@link ConversionReport#producerNote()}: {@code " (suspected cause: PHPWord, ..)"}).
	 * @since 17.3.8 (CR-089 phase 8)
	 */
	public OutputIncompleteException(ConversionReport.Entry entry, Throwable cause, String producerNote) {
		super(entry.getCode() + (entry.getDetail().isEmpty() ? "" : ": " + entry.getDetail())
				+ (producerNote == null ? "" : producerNote), cause);
		this.entry = entry;
	}

	/** What was left out: its code ({@code render.element.failed}, {@code render.smartart.not_drawn} ..) and detail */
	public ConversionReport.Entry getEntry() {
		return entry;
	}
}
