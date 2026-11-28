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
package org.docx4j.model.images;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

import org.docx4j.Docx4jProperties;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A linked picture in PDF output (CR-089 D3): an {@code a:blip r:link}, or a VML {@code v:imagedata} naming an external
 * relationship, which has no copy in the package.
 *
 * <p>Until 17.3.8 docx4j wrote the picture's URL into the FO, and FOP fetched it as it rendered, whatever its scheme
 * and host, with no timeout: a server converting uploaded documents fetched every URL they linked (an internal host, a
 * local image through a {@code file:} link, embedded in the PDF it returned), and a host that didn't answer held the
 * conversion for minutes a picture (CR-089 round 2, P1: sixteen pictures, about 2.5 minutes each).  docx4j's load has
 * never fetched an external target ({@code loadExternalTargets}, false by default).</p>
 *
 * <p>Now, by default, a linked picture is not fetched: its frame is left empty at its extent and the picture reported
 * as left out ({@value #CODE}), so {@link org.docx4j.convert.out.ErrorHandling#STRICT strict} refuses the document.
 * With {@value #PROPERTY}{@code =true} docx4j fetches it itself, as the conversion meets it, http and https only, with a
 * timeout ({@value #TIMEOUT_PROPERTY}, milliseconds, default {@value #DEFAULT_TIMEOUT}) and a size limit
 * ({@value #MAX_BYTES_PROPERTY}, default 32 MB); a picture fetched is drawn as an embedded one is, and one that can't
 * be fetched is left out and reported, as before the output is written.  Within one conversion each URL is fetched
 * once, and a host that didn't answer is not asked again.  HTML output is unchanged: it names the URL, and the
 * reader's browser fetches it.</p>
 *
 * @since 17.3.8
 */
public final class LinkedPictures {

	private static final Logger log = LoggerFactory.getLogger(LinkedPictures.class);

	/** A linked picture not drawn: not fetched, or its fetch failed */
	public static final String CODE = "render.picture.linked";

	/** Whether docx4j fetches a linked picture for PDF output (http and https only); false by default */
	public static final String PROPERTY = "docx4j.convert.out.images.fetchLinked";

	/** The fetch's connect and read timeout, in milliseconds */
	public static final String TIMEOUT_PROPERTY = "docx4j.convert.out.images.fetchLinked.timeoutMillis";

	/** The most bytes a fetched picture may have */
	public static final String MAX_BYTES_PROPERTY = "docx4j.convert.out.images.fetchLinked.maxBytes";

	static final int DEFAULT_TIMEOUT = 10000;
	static final int DEFAULT_MAX_BYTES = 32 * 1024 * 1024;

	private LinkedPictures() {}

	/** What one conversion has fetched, and the hosts that didn't answer, so as not to wait on them again */
	private static final class Memo {
		final Map<String, byte[]> fetched = new HashMap<>();
		final Map<String, String> deadHosts = new HashMap<>();
		int count = 0;
	}

	private static final Map<ConversionReport, Memo> MEMOS = Collections.synchronizedMap(new WeakHashMap<>());

	/**
	 * The linked picture at this target, as a part the image handler stores as it does an embedded picture; or null,
	 * where it is not fetched or its fetch failed, reported ({@value #CODE}, left out).
	 */
	static BinaryPart forOutput(String target) {
		if (!Docx4jProperties.getProperty(PROPERTY, false)) {
			ConversionReport.warnLeftOut(log, CODE, target + " (a linked picture, not fetched: " + PROPERTY
					+ " is false; its frame is empty)");
			return null;
		}
		ConversionReport report = ConversionReport.current();
		Memo memo = report == null ? new Memo() : MEMOS.computeIfAbsent(report, r -> new Memo());
		byte[] bytes;
		synchronized (memo) {
			bytes = memo.fetched.get(target);
			if (bytes == null) {
				String why = fetch(target, memo);
				if (why != null) {
					ConversionReport.warnLeftOut(log, CODE, target + " (a linked picture, not drawn: " + why + ")");
					return null;
				}
				bytes = memo.fetched.get(target);
			}
			memo.count++;
			try {
				BinaryPart part = new BinaryPart(new PartName("/word/media/linked" + memo.count + "." + extension(bytes)));
				part.setBinaryData(bytes);
				part.setContentType(new org.docx4j.openpackaging.contenttype.ContentType(contentType(bytes)));
				return part;
			} catch (Exception e) {
				ConversionReport.warnLeftOut(log, CODE, target + " (a linked picture, not drawn: " + e + ")", e);
				return null;
			}
		}
	}

	/** Fetches the target into the memo; null where it was fetched, else why not */
	private static String fetch(String target, Memo memo) {
		URI uri;
		try {
			uri = new URI(target.trim());
		} catch (Exception e) {
			return "not a URI";
		}
		String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
		if (!scheme.equals("http") && !scheme.equals("https")) {
			return "the scheme is " + (scheme.isEmpty() ? "none" : scheme) + ", not http or https";
		}
		String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
		String dead = memo.deadHosts.get(host);
		if (dead != null) return "its host didn't answer earlier in this conversion (" + dead + ")";
		int timeout = Docx4jProperties.getProperty(TIMEOUT_PROPERTY, DEFAULT_TIMEOUT);
		int max = Docx4jProperties.getProperty(MAX_BYTES_PROPERTY, DEFAULT_MAX_BYTES);
		HttpURLConnection c = null;
		try {
			c = (HttpURLConnection) uri.toURL().openConnection();
			c.setConnectTimeout(timeout);
			c.setReadTimeout(timeout);
			c.setInstanceFollowRedirects(true); // within http and https: HttpURLConnection doesn't follow to another scheme
			c.setRequestProperty("User-Agent", "docx4j");
			int status = c.getResponseCode();
			if (status / 100 != 2) return "HTTP " + status;
			long deadline = System.nanoTime() + 3L * timeout * 1000000L;
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			try (InputStream in = c.getInputStream()) {
				byte[] buf = new byte[8192];
				for (int n; (n = in.read(buf)) > 0;) {
					out.write(buf, 0, n);
					if (out.size() > max) return "larger than " + MAX_BYTES_PROPERTY + " (" + max + " bytes)";
					if (System.nanoTime() > deadline) return "still arriving after " + (3L * timeout) + " ms";
				}
			}
			if (out.size() == 0) return "no bytes";
			memo.fetched.put(target, out.toByteArray());
			return null;
		} catch (java.net.SocketTimeoutException | java.net.ConnectException | java.net.UnknownHostException e) {
			memo.deadHosts.put(host, e.getClass().getSimpleName());
			return "its host didn't answer: " + e;
		} catch (Exception e) {
			return "the fetch failed: " + e;
		} finally {
			if (c != null) c.disconnect();
		}
	}

	private static String contentType(byte[] b) {
		if (starts(b, 0x89, 'P', 'N', 'G')) return "image/png";
		if (starts(b, 0xFF, 0xD8)) return "image/jpeg";
		if (starts(b, 'G', 'I', 'F')) return "image/gif";
		if (starts(b, 'B', 'M')) return "image/bmp";
		if (starts(b, 'I', 'I', 42, 0) || starts(b, 'M', 'M', 0, 42)) return "image/tiff";
		if (starts(b, 0xD7, 0xCD, 0xC6, 0x9A) || starts(b, 1, 0, 9, 0)) return "image/x-wmf";
		if (starts(b, 1, 0, 0, 0)) return "image/x-emf";
		return "application/octet-stream";
	}

	private static String extension(byte[] b) {
		switch (contentType(b)) {
			case "image/png": return "png";
			case "image/jpeg": return "jpeg";
			case "image/gif": return "gif";
			case "image/bmp": return "bmp";
			case "image/tiff": return "tiff";
			case "image/x-wmf": return "wmf";
			case "image/x-emf": return "emf";
			default: return "bin";
		}
	}

	private static boolean starts(byte[] b, int... head) {
		if (b.length < head.length) return false;
		for (int i = 0; i < head.length; i++) {
			if ((b[i] & 0xFF) != head[i]) return false;
		}
		return true;
	}
}
