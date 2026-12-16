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

import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decoded pictures made fit to draw.
 *
 * @since 17.3.9
 */
public final class Bitmaps {

	private static final Logger log = LoggerFactory.getLogger(Bitmaps.class);

	private Bitmaps() {
	}

	/**
	 * The picture in sRGB where its colour space is neither RGB nor grey: a CMYK or YCCK JPEG, which ImageIO decodes to
	 * a four-channel image.  Java2D draws such an image, but a PNG can't hold it, so an SVG it was drawn into (a shape's
	 * picture fill, a picture's effects) carried an empty image: the neurotic bench's 617c1284c9, whose photograph (a
	 * shape's fill) is a Photoshop CMYK JPEG, lost it in each of its redlines.  Converted as picture compression
	 * converts one ({@link PictureCompression#toRgb}: in one pass where its colour space is an ICC profile), else drawn
	 * into an sRGB image pixel by pixel, as Java2D draws it.  Any other picture is returned as it is.
	 */
	public static BufferedImage rgb(BufferedImage image) {
		if (image == null) return null;
		int type = image.getColorModel().getColorSpace().getType();
		if (type == ColorSpace.TYPE_RGB || type == ColorSpace.TYPE_GRAY) return image;
		BufferedImage fast = PictureCompression.toRgb(image);
		if (fast != image) return fast;
		try {
			BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(),
					image.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
			java.awt.Graphics2D g = out.createGraphics();
			try {
				g.drawImage(image, 0, 0, null);
			} finally {
				g.dispose();
			}
			return out;
		} catch (RuntimeException e) {
			log.debug("The picture's colours weren't converted to sRGB: " + e);
			return image;
		}
	}
}
