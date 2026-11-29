/*
   Licensed to Plutext Pty Ltd under one or more contributor license agreements.  
   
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
package org.docx4j.convert.out.fo;

import java.io.File;
import java.net.MalformedURLException;

import org.docx4j.model.images.FileConversionImageHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** This is a File-based ImageHandler, for generating images used in FO/PDF-documents
 */
public class FOConversionImageHandler extends FileConversionImageHandler {
	
	private final static Logger log = LoggerFactory.getLogger(FOConversionImageHandler.class);
	

	/** Create a PDFConversionImageHandler, 
	 * the images are generated in the java.io.tmpdir directory, runs are differentiated with an uuid
	 */
	public FOConversionImageHandler() {
		super(null, true);
	}

	/** Create a PDFConversionImageHandler
	 * 
	 * @param imageDirPath Path where the images should be stored
	 * @param includeUUID, if a uuid should be used in the image name to differentiate the runs
	 */
	public FOConversionImageHandler(String imageDirPath, boolean includeUUID) {
		super(imageDirPath, includeUUID);
	}

	/** The picture as FOP is to read it: a PNG's text chunks that FOP's image loading can't get past are dropped
	 *  ({@link #withoutUndefinedTextCompression}).  @since 17.3.8 */
	@Override
	protected String storeImage(org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart binaryPart, byte[] bytes,
			File folder, String filename) throws org.docx4j.openpackaging.exceptions.Docx4JException {
		byte[] forFop = withoutUndefinedTextCompression(bytes);
		if (forFop != bytes) {
			log.info("A text chunk (zTXt, iTXt) of " + (binaryPart == null ? filename : binaryPart.getPartName())
					+ " names a compression method PNG doesn't define; dropped, so that FOP can read the picture");
		}
		return super.storeImage(binaryPart, forFop, folder, filename);
	}

	private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

	/**
	 * A PNG without its compressed text chunks (zTXt, or iTXt marked compressed) whose compression method isn't 0, the
	 * one PNG defines; the bytes themselves where there is none, or where they aren't a PNG whose chunks can be walked.
	 *
	 * <p>The JDK's PNG reader accepts such a chunk, and its metadata then can't be presented as a tree
	 * ({@code PNGMetadata.getNativeTree} indexes its table of method names, of one entry, with the method:
	 * ArrayIndexOutOfBoundsException).  xmlgraphics-commons asks for that tree before it chooses an image loader
	 * ({@code ImageLoaderFactoryRaw.isSupported}), without a catch, so FOP failed to draw the page and the whole PDF
	 * was lost (CR-089 round 3, class V: a 1-bit PNG whose zTXt named method 9).  A text chunk is ancillary: nothing
	 * drawn changes.</p>
	 */
	static byte[] withoutUndefinedTextCompression(byte[] bytes) {
		if (bytes == null || bytes.length < PNG_SIGNATURE.length + 12) return bytes;
		for (int i = 0; i < PNG_SIGNATURE.length; i++) {
			if (bytes[i] != PNG_SIGNATURE[i]) return bytes;
		}
		java.io.ByteArrayOutputStream out = null;
		int copiedTo = 0; // bytes before this are in out, where out is in use
		int i = PNG_SIGNATURE.length;
		while (i + 12 <= bytes.length) {
			long length = ((bytes[i] & 0xFFL) << 24) | ((bytes[i + 1] & 0xFF) << 16) | ((bytes[i + 2] & 0xFF) << 8) | (bytes[i + 3] & 0xFF);
			if (length > bytes.length - i - 12) return bytes; // not a chunk we can walk past: leave it to FOP
			String type = new String(bytes, i + 4, 4, java.nio.charset.StandardCharsets.ISO_8859_1);
			int data = i + 8;
			int end = data + (int) length + 4; // past its CRC
			if (undefinedCompression(type, bytes, data, (int) length)) {
				if (out == null) out = new java.io.ByteArrayOutputStream(bytes.length);
				out.write(bytes, copiedTo, i - copiedTo);
				copiedTo = end;
			}
			i = end;
			if ("IEND".equals(type)) break;
		}
		if (out == null) return bytes;
		out.write(bytes, copiedTo, bytes.length - copiedTo);
		return out.toByteArray();
	}

	/** Whether a chunk is zTXt, or iTXt with its compression flag set, naming a compression method other than 0 */
	private static boolean undefinedCompression(String type, byte[] b, int data, int length) {
		boolean ztxt = "zTXt".equals(type);
		if (!ztxt && !"iTXt".equals(type)) return false;
		int k = data;
		while (k < data + length && b[k] != 0) k++; // the keyword, 1 to 79 bytes, then a null
		if (ztxt) {
			return k + 1 < data + length && b[k + 1] != 0; // compression method
		}
		return k + 2 < data + length && b[k + 1] == 1 && b[k + 2] != 0; // compression flag, then method
	}

	@Override
	protected String setupImageUri(File imageFile) {
		// file:///"
		try {
			return imageFile.toURI().toURL().toString();
		} catch (MalformedURLException e) {
			log.error(e.getMessage(), e);
			return imageFile.getName();
		}
	}
}
