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

	/** The picture as FOP is to read it: a PNG's chunks that FOP's image loading can't get past are dropped
	 *  ({@link #pngForFop}).  @since 17.3.8 */
	@Override
	protected String storeImage(org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart binaryPart, byte[] bytes,
			File folder, String filename) throws org.docx4j.openpackaging.exceptions.Docx4JException {
		java.util.List<String> dropped = new java.util.ArrayList<String>(1);
		byte[] forFop = pngForFop(bytes, dropped);
		if (forFop != bytes) {
			String picture = String.valueOf(binaryPart == null ? filename : binaryPart.getPartName());
			if (dropped.contains("zTXt") || dropped.contains("iTXt")) {
				log.info("A text chunk (zTXt, iTXt) of " + picture
						+ " names a compression method PNG doesn't define; dropped, so that FOP can read the picture");
			}
			if (dropped.contains("tRNS")) {
				log.info(picture + " has an alpha channel and a tRNS chunk, which PNG forbids together (libpng ignores the chunk);"
						+ " dropped, so that FOP can read the picture");
			}
		}
		return super.storeImage(binaryPart, forFop, folder, filename);
	}

	private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

	/** {@link #pngForFop(byte[], java.util.List)}, not saying what was dropped */
	static byte[] pngForFop(byte[] bytes) {
		return pngForFop(bytes, null);
	}

	/**
	 * A PNG without the chunks FOP's image loading can't get past; the bytes themselves where there is none, or where
	 * they aren't a PNG whose chunks can be walked.  The walk reads each chunk's length and type and skips its data, so
	 * it costs a few hundred nanoseconds a picture, and copies the picture only where it drops a chunk.  Two kinds:
	 *
	 * <p>A compressed text chunk (zTXt, or iTXt marked compressed) whose compression method isn't 0, the one PNG
	 * defines.  The JDK's PNG reader accepts such a chunk, and its metadata then can't be presented as a tree
	 * ({@code PNGMetadata.getNativeTree} indexes its table of method names, of one entry, with the method:
	 * ArrayIndexOutOfBoundsException).  xmlgraphics-commons asks for that tree before it chooses an image loader
	 * ({@code ImageLoaderFactoryRaw.isSupported}), without a catch, so FOP failed to draw the page and the whole PDF
	 * was lost (CR-089 round 3, class V: a 1-bit PNG whose zTXt named method 9).  A text chunk is ancillary: nothing
	 * drawn changes.</p>
	 *
	 * <p>A tRNS chunk in a picture with an alpha channel (colour type 4, grey with alpha, or 6, RGB with alpha), where
	 * PNG forbids it: the alpha channel already says each pixel's transparency.  xmlgraphics-commons 2.12's
	 * {@code PNGFile} throws a RuntimeException on one ("PNG image already has alpha, cant have tRNS chunk."), which
	 * FOP's loading doesn't catch, so the whole PDF was lost; the JDK's reader fails on it too (CR-089 round 9, class
	 * V4: an 850 by 140 RGBA picture in a Word document).  libpng warns ("tRNS: invalid with alpha channel") and
	 * ignores the chunk, so without it the picture is drawn as libpng draws it.</p>
	 *
	 * @param dropped where not null, the type of each chunk dropped is added to it
	 */
	static byte[] pngForFop(byte[] bytes, java.util.List<String> dropped) {
		if (bytes == null || bytes.length < PNG_SIGNATURE.length + 12) return bytes;
		for (int i = 0; i < PNG_SIGNATURE.length; i++) {
			if (bytes[i] != PNG_SIGNATURE[i]) return bytes;
		}
		java.io.ByteArrayOutputStream out = null;
		int copiedTo = 0; // bytes before this are in out, where out is in use
		int colourType = -1; // IHDR's, once read
		int i = PNG_SIGNATURE.length;
		while (i + 12 <= bytes.length) {
			long length = ((bytes[i] & 0xFFL) << 24) | ((bytes[i + 1] & 0xFF) << 16) | ((bytes[i + 2] & 0xFF) << 8) | (bytes[i + 3] & 0xFF);
			if (length > bytes.length - i - 12) return bytes; // not a chunk we can walk past: leave it to FOP
			String type = new String(bytes, i + 4, 4, java.nio.charset.StandardCharsets.ISO_8859_1);
			int data = i + 8;
			int end = data + (int) length + 4; // past its CRC
			if ("IHDR".equals(type) && length >= 13) {
				colourType = bytes[data + 9] & 0xFF;
			}
			if (undefinedCompression(type, bytes, data, (int) length)
					|| ("tRNS".equals(type) && (colourType == 4 || colourType == 6))) {
				if (out == null) out = new java.io.ByteArrayOutputStream(bytes.length);
				out.write(bytes, copiedTo, i - copiedTo);
				copiedTo = end;
				if (dropped != null) dropped.add(type);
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
