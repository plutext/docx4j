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
package org.docx4j.openpackaging.parts.WordprocessingML;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.Base64;

import org.docx4j.XmlUtils;
import org.docx4j.anon.Anonymize;
import org.docx4j.openpackaging.packages.ProtectDocument;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.org.apache.poi.poifs.crypt.HashAlgorithm;
import org.docx4j.wml.CTDocProtect;
import org.docx4j.wml.CTSettings;
import org.docx4j.wml.CTWriteProtection;
import org.docx4j.wml.STDocProtect;
import org.junit.Test;

/**
 * ISO/IEC 29500's password attributes on w:documentProtection and w:writeProtection (CR-088 part 1): until 17.3.10
 * docx4j had only ECMA-376 1st edition's, and a document whose settings it read lost the password's hash, though not
 * the restriction.
 */
public class IsoPasswordAttributesTest {

	private static final String ISO = " w:algorithmName=\"SHA-512\" w:hashValue=\"aGFzaGhhc2g=\" w:saltValue=\"c2FsdHNhbHQ=\" w:spinCount=\"100000\"";

	/** A document protected in ISO's form, both ways, saved */
	private static WordprocessingMLPackage protectedPkg() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().addParagraphOfText("x");
		pkg.getMainDocumentPart().getDocumentSettingsPart(true).setJaxbElement((CTSettings) XmlUtils.unwrap(XmlUtils.unmarshalString(
				"<w:settings xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:writeProtection w:recommended=\"1\"" + ISO
				+ "/><w:documentProtection w:edit=\"readOnly\" w:enforcement=\"1\"" + ISO + "/></w:settings>")));
		return reload(pkg);
	}

	private static WordprocessingMLPackage reload(WordprocessingMLPackage pkg) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		pkg.save(out);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(out.toByteArray()));
	}

	private static CTSettings settings(WordprocessingMLPackage pkg) throws Exception {
		return pkg.getMainDocumentPart().getDocumentSettingsPart().getContents();
	}

	@Test
	public void keptThroughAReadAndASave() throws Exception {
		WordprocessingMLPackage pkg = protectedPkg();
		assertNotNull(settings(pkg)); // read, so written anew
		CTSettings settings = settings(reload(pkg));

		CTDocProtect edit = settings.getDocumentProtection();
		assertEquals(STDocProtect.READ_ONLY, edit.getEdit());
		assertTrue(edit.isEnforcement());
		assertEquals("SHA-512", edit.getAlgorithmName());
		assertArrayEquals("hashhash".getBytes("US-ASCII"), edit.getHashValue());
		assertArrayEquals("saltsalt".getBytes("US-ASCII"), edit.getSaltValue());
		assertEquals(BigInteger.valueOf(100000), edit.getSpinCount());
		assertNull("nothing in the other form", edit.getHash());

		CTWriteProtection write = settings.getWriteProtection();
		assertEquals("SHA-512", write.getAlgorithmName());
		assertArrayEquals("hashhash".getBytes("US-ASCII"), write.getHashValue());
		assertArrayEquals("saltsalt".getBytes("US-ASCII"), write.getSaltValue());
		assertEquals(BigInteger.valueOf(100000), write.getSpinCount());
	}

	/** Not two passwords in one document: docx4j writes the older form, as Word does */
	@Test
	public void aNewPasswordReplacesIt() throws Exception {
		WordprocessingMLPackage pkg = protectedPkg();
		ProtectDocument protect = new ProtectDocument(pkg);
		protect.restrictEditing(STDocProtect.COMMENTS, "new", HashAlgorithm.sha512);
		noIsoPassword(settings(pkg).getDocumentProtection());
		assertNotNull(settings(pkg).getDocumentProtection().getHash());
		assertTrue(protect.validateProtectionPassword("new"));
		assertFalse(protect.validateProtectionPassword("old"));
	}

	@Test
	public void noPasswordRemovesIt() throws Exception {
		WordprocessingMLPackage pkg = protectedPkg();
		new ProtectDocument(pkg).restrictEditing(STDocProtect.READ_ONLY);
		noIsoPassword(settings(pkg).getDocumentProtection());
		assertNull(settings(pkg).getDocumentProtection().getHash());
	}

	/** Anonymised, the protection stays and the password doesn't (CR-019) */
	@Test
	public void theAnonymiserClearsIt() throws Exception {
		WordprocessingMLPackage pkg = protectedPkg();
		new Anonymize(pkg).go();
		String xml = XmlUtils.marshaltoString(settings(reload(pkg)));
		assertTrue(xml, xml.contains("documentProtection") && xml.contains("writeProtection"));
		for (String gone : new String[] { "algorithmName", "hashValue", "saltValue", "spinCount" }) {
			assertFalse(gone + " in " + xml, xml.contains(gone));
		}
	}

	/** Word opened both with this password (2026-12-29): the hash of the password, and of its legacy hash */
	@Test
	public void thePasswordIsChecked() throws Exception {
		String salt = "jfDXuTbcseUfcSq8CV+3dw==";
		for (String hash : new String[] {
				"n+iRrEfu2Td2Ez0ONbEwGgKa4Sg98ycTxl9th8AE6wA4UGvjjtMXp1NLnY+HASTSNzxcHpg5t8hRHsumG8cYHw==",
				"DrywHPcp+Xh7RXXsai0fuSW1U4cFWU1daBAV0H97DncE9ybP2exJj01VGRWoIulPjZWGHkqTrDVj/z9/0bpxLQ==" }) {
			WordprocessingMLPackage pkg = protectedPkg();
			CTDocProtect protection = settings(pkg).getDocumentProtection();
			protection.setHashValue(Base64.getDecoder().decode(hash));
			protection.setSaltValue(Base64.getDecoder().decode(salt));
			ProtectDocument protect = new ProtectDocument(pkg);
			assertTrue(protect.validateProtectionPassword("Docx4jTest"));
			assertFalse(protect.validateProtectionPassword("docx4jtest"));
			assertFalse(protect.validateProtectionPassword(""));
		}
	}

	/** What can't be checked isn't the password, and isn't an exception or a long wait */
	@Test
	public void whatCannotBeCheckedIsNotThePassword() throws Exception {
		WordprocessingMLPackage pkg = protectedPkg();
		CTDocProtect protection = settings(pkg).getDocumentProtection();
		ProtectDocument protect = new ProtectDocument(pkg);
		assertFalse(protect.validateProtectionPassword(null));
		protection.setSpinCount(BigInteger.valueOf(Integer.MAX_VALUE));
		assertFalse(protect.validateProtectionPassword("x"));
		protection.setSpinCount(BigInteger.valueOf(1));
		protection.setAlgorithmName("SHA-9");
		assertFalse(protect.validateProtectionPassword("x"));
	}

	private static void noIsoPassword(CTDocProtect protection) {
		assertNull(protection.getAlgorithmName());
		assertNull(protection.getHashValue());
		assertNull(protection.getSaltValue());
		assertNull(protection.getSpinCount());
	}
}
