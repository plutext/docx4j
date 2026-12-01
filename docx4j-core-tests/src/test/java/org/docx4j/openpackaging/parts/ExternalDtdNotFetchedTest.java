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
package org.docx4j.openpackaging.parts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.wml.Hdr;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * GHSA-q8jw-hpfh-3mr9: a part read as stored (not yet unmarshalled) through {@link JaxbXmlPart#getXMLStreamReader}, as
 * the OpenDoPE steps read one, never fetches the external DTD its DOCTYPE names.  Before 17.3.8 that reader left
 * SUPPORT_DTD at its default, true, and the parser fetched the DOCTYPE's SYSTEM URL: a request from the server to any
 * address the document named.  A listener on the loopback interface counts the connections.
 */
public class ExternalDtdNotFetchedTest {

	private ServerSocket listener;
	private final AtomicInteger connections = new AtomicInteger();

	@Before
	public void listen() throws IOException {
		listener = new ServerSocket(0, 5, InetAddress.getLoopbackAddress());
		Thread t = new Thread(() -> {
			try {
				while (true) {
					try (Socket s = listener.accept()) {
						connections.incrementAndGet();
						OutputStream o = s.getOutputStream();
						o.write("HTTP/1.0 200 OK\r\nContent-Type: application/xml-dtd\r\n\r\n<!ENTITY x 'y'>".getBytes(StandardCharsets.US_ASCII));
					}
				}
			} catch (IOException closed) {
				// the test is over
			}
		});
		t.setDaemon(true);
		t.start();
	}

	@After
	public void close() throws IOException {
		listener.close();
	}

	/** A docx whose header part names an external DTD on the listener */
	private WordprocessingMLPackage withDoctype() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		HeaderPart hp = new HeaderPart();
		Hdr hdr = new Hdr();
		hdr.getContent().add(pkg.getMainDocumentPart().createParagraphOfText("HEADER TEXT"));
		hp.setJaxbElement(hdr);
		pkg.getMainDocumentPart().addTargetPart(hp);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		pkg.save(bytes);
		String url = "http://127.0.0.1:" + listener.getLocalPort() + "/external.dtd";
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		boolean rewritten = false;
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(bytes.toByteArray()));
				ZipOutputStream zip = new ZipOutputStream(out)) {
			for (ZipEntry e; (e = in.getNextEntry()) != null;) {
				byte[] b = in.readAllBytes();
				if (e.getName().matches("word/header\\d*\\.xml")) {
					String x = new String(b, StandardCharsets.UTF_8)
							.replaceFirst("(<\\?xml[^>]*\\?>)", "$1<!DOCTYPE w:hdr SYSTEM \"" + url + "\">");
					assertTrue(x, x.contains("<!DOCTYPE"));
					b = x.getBytes(StandardCharsets.UTF_8);
					rewritten = true;
				}
				zip.putNextEntry(new ZipEntry(e.getName()));
				zip.write(b);
				zip.closeEntry();
			}
		}
		assertTrue(rewritten);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(out.toByteArray()));
	}

	private static HeaderPart header(WordprocessingMLPackage pkg) {
		for (Part p : pkg.getParts().getParts().values()) {
			if (p instanceof HeaderPart) return (HeaderPart) p;
		}
		throw new AssertionError("no header part");
	}

	@Test
	public void theStreamReaderOfAPartNotYetUnmarshalledFetchesNothing() throws Exception {
		HeaderPart hp = header(withDoctype());
		assertFalse("the header is read as stored", hp.isUnmarshalled());
		StringBuilder text = new StringBuilder();
		XMLStreamReader r = hp.getXMLStreamReader(null);
		while (r.hasNext()) {
			if (r.next() == XMLStreamConstants.CHARACTERS) text.append(r.getText());
		}
		r.close();
		Thread.sleep(200);
		assertEquals("connections to the DOCTYPE's URL", 0, connections.get());
		assertTrue(text.toString(), text.toString().contains("HEADER TEXT"));
	}

	@Test
	public void unmarshallingThePartFetchesNothing() throws Exception {
		HeaderPart hp = header(withDoctype());
		Hdr hdr = hp.getJaxbElement();
		Thread.sleep(200);
		assertEquals("connections to the DOCTYPE's URL", 0, connections.get());
		assertTrue(hdr != null && !hdr.getContent().isEmpty());
	}
}
