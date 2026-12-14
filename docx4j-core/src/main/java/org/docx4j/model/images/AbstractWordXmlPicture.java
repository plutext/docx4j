package org.docx4j.model.images;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.docx4j.relationships.Relationship;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.Text;

/**
 * Generate HTML/XSLFO  
 */
public abstract class AbstractWordXmlPicture {
	
	protected static Logger log = LoggerFactory.getLogger(AbstractWordXmlPicture.class);
	
	WordprocessingMLPackage wmlPackage;
    protected Dimensions dimensions;

	/** The picture's bytes, where they are a Windows metafile this build can draw
	 *  (see {@link #renderMetafile}); null otherwise.  Until 17.1.0 this field was
	 *  declared and tested but never assigned, so the WMF branch below was dead code
	 *  and both WMF and EMF fell through to an &lt;img&gt;/fo:external-graphic naming
	 *  a file neither a browser nor FOP can decode (CR-011 §2). */
	protected BinaryPart metaFile;

	/** The metafile rendered as SVG, where that succeeded.  @since 17.1.0 */
	protected Document metaFileSvg;

	/** Set on the pictures the XSL-FO exporters build, not the HTML ones: the two
	 *  want a metafile represented differently.  @since 17.1.0 */
	protected boolean forXslFo;

	protected final static String IMAGE_URL = "http://docxwave.appspot.com/image?";

	/** What of the bitmap Word draws in the frame ({@code a:srcRect}, or a VML
	 *  {@code v:imagedata}'s crop attributes).  @since 17.3.0 (CR-029) */
	protected PictureCrop crop = PictureCrop.NONE;

	/** Whether the image handler crops the bitmap (so the frame's inset, for an edge
	 *  which moves out, is drawn too); false for a handler which does not.  @since 17.3.0 */
	private boolean cropApplied;

	/** The picture's colour adjustments ({@code a:blip}'s effect children, or {@code v:imagedata}'s
	 *  attributes), which the image handler applies in XSL-FO and HTML output.  @since 17.3.7 (CR-084) */
	protected PictureRecolour recolour = PictureRecolour.NONE;

	/** Whether the image handler wrote the picture with its colour adjustments applied (an
	 *  {@link AbstractConversionImageHandler} says so when it has).  @since 17.3.7 */
	private boolean recolourApplied;

	/** The picture's part, a bitmap the output names (not a metafile drawn as SVG), for
	 *  its effects (CR-081); null where there is none.  @since 17.3.7 */
	protected BinaryPart picturePart;

	/** @return whether the image handler cut the bitmap to the crop  @since 17.3.7 */
	protected boolean isCropApplied() {
		return cropApplied;
	}

	/** The picture with its effects for the HTML output, an element of document in the
	 *  img's place; null where it has none drawn (WordXmlPictureE20, CR-081).  @since 17.3.7 */
	protected Element createHtmlEffectsElement(Document document) {
		return null;
	}

	/** @return the picture's crop; {@link PictureCrop#NONE} for the whole bitmap
	 *  @since 17.3.0 */
	public PictureCrop getCrop() {
		return crop;
	}

	/** @return the picture's colour adjustments; {@link PictureRecolour#NONE} for none
	 *  @since 17.3.7 (CR-084) */
	public PictureRecolour getRecolour() {
		return recolour;
	}

	/** @return whether the image handler applied the colour adjustments to the picture
	 *  it wrote (XSL-FO and HTML output)  @since 17.3.7 */
	protected boolean isRecolourApplied() {
		return recolourApplied;
	}

	/** Set by {@link AbstractConversionImageHandler} when the picture it wrote is the adjusted one: not by the
	 *  handler's kind alone, since an external picture, or one that can't be read, is written as stored */
	void setRecolourApplied(boolean applied) {
		this.recolourApplied = applied;
	}

	/** @return whether this picture is being converted for XSL-FO (PDF) output
	 *  @since 17.3.0 */
	public boolean isForXslFo() {
		return forXslFo;
	}

	/** @return the width of the frame the document gives the picture, in points; 0 where
	 *  it states none  @since 17.3.0 */
	public double getWidthInPoints() {
		return dimensions == null ? 0 : lengthInPoints(dimensions.width, dimensions.widthUnit);
	}

	/** @return the height of the frame, in points; 0 where the document states none
	 *  @since 17.3.0 */
	public double getHeightInPoints() {
		return dimensions == null ? 0 : lengthInPoints(dimensions.height, dimensions.heightUnit);
	}

	/** @return the package the picture is in (null where not known)  @since 17.3.0 */
	public WordprocessingMLPackage getWmlPackage() {
		return wmlPackage;
	}

    public static DocumentFragment getHtmlDocumentFragment(AbstractWordXmlPicture picture) {

    	DocumentFragment docfrag=null;
    	Document d=null;
    	try {
        	if (picture==null) {
    			log.warn("picture was null!");
    				d = XmlUtils.getNewDocumentBuilder().newDocument();
    			Element span = d.createElement("span");
    			span.setAttribute("style", "color:red;");
    			d.appendChild(span);

    			Text err = d.createTextNode( "[null img]" );
    			span.appendChild(err);

        	} else if (picture.metaFileSvg!=null) {
				// A metafile, drawn as inline SVG: vectors, and text a browser can select.
				d = picture.metaFileSvg;
			} else {
				// Usual case; also a metafile represented as a PNG (@src is the PNG)
			    d = picture.createHtmlImageElement();
			}
		} catch (Exception e) {
			log.error(e.getMessage(), e);
				d = XmlUtils.getNewDocumentBuilder().newDocument();
			Element span = d.createElement("span");
			span.setAttribute("style", "color:red;");
			d.appendChild(span);
			
			Text err = d.createTextNode( e.getMessage() );
			span.appendChild(err);
		}
		docfrag = d.createDocumentFragment();
		docfrag.appendChild(d.getDocumentElement());
		return docfrag;
    }
	
	
	/** The img's style attribute in HTML: the style as it is.  @since 17.3.7 */
	protected String htmlStyle() {
		return style;
	}

	public Document createHtmlImageElement()
    {

        try {
            // Create a DOM builder and parse the fragment
            Document document = XmlUtils.getNewDocumentBuilder().newDocument();
            Element effects = createHtmlEffectsElement(document);
            Element imageElement  = effects != null ? effects : document.createElement("img");

            if (effects == null) {
            if (src !=null && !src.equals(""))
            {
            	imageElement.setAttribute("src", src);
            }

            if (id !=null && !id.equals("") )
            {
            	imageElement.setAttribute("id", id);
            }

            if (alt !=null && !alt.equals("") )
            {
            	imageElement.setAttribute("alt", alt);
            }

            String htmlStyle = htmlStyle();
            if (htmlStyle !=null && !htmlStyle.equals("") )
            {
            	imageElement.setAttribute("style", htmlStyle);
            }

            /* The picture at its size: CSS fixes a pixel at 1/96in and a point at 1/72in, and
             * docx4j sets the text beside it in points, so the frame's points are 4/3 as many
             * pixels.  Until 17.3.7 the points were written as pixels (a 72dpi convention shared
             * with the FO output, where FOP reads px so), which drew every picture at three
             * quarters of its size against its text, and shrank and resampled a 96dpi screenshot
             * Word sizes a pixel to 1/96in; a VML picture's inches were written as pixels too
             * (CR-080 D14).  @since 17.3.7 */
            if (dimensions.width>0)
            {
            	imageElement.setAttribute("width",  Long.toString(cssPixels(dimensions.width, dimensions.widthUnit)));
            }

            if (dimensions.height>0)
            {
            	imageElement.setAttribute("height", Long.toString(cssPixels(dimensions.height, dimensions.heightUnit)));
            }
            } // an <img>

            if (hlinkRef !=null && !hlinkRef.equals("")
            		&& !org.docx4j.convert.out.common.writer.LinkTargets.isSafe(hlinkRef))
            {
            	// CR-056: a script-scheme click target; the picture, with no link
            	log.warn(org.docx4j.convert.out.common.writer.LinkTargets.refusedMessage(hlinkRef));
            }
            else if (hlinkRef !=null && !hlinkRef.equals(""))
            {
            	Element linkElement = document.createElement("a");

                linkElement.setAttribute( "href", hlinkRef);

                if (targetFrame !=null && !targetFrame.equals(""))
                {
                	linkElement.setAttribute( "target", targetFrame);
                }

                if (tooltip !=null && !tooltip.equals(""))
                {
                	linkElement.setAttribute( "title", tooltip);
                }

                linkElement.appendChild(imageElement);

                imageElement = linkElement;
            }
            
            document.appendChild(imageElement);
            
            return document;
            
        } catch (Exception e) {
        	e.printStackTrace();
        	log.error(e.getMessage(), e);
            return null;
        }
        
    }

	/** A length for XSL-FO: as many decimals as it takes, at most two, and no trailing
	 *  zeros.  Word states a picture's size in EMU, so 857250 EMU is 67.5pt, not 67.
	 *  @since 17.1.0 */
	protected static String length(double v) {
		String s = String.format(java.util.Locale.ROOT, "%.2f", v);
		while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) {
			s = s.substring(0, s.length()-1);
		}
		return s;
	}

	protected Document createXslFoImageElement()
    {

        try {
            // Create a DOM builder and parse the fragment
            Document document = XmlUtils.getNewDocumentBuilder().newDocument();

            if (metaFileSvg!=null) {
            	/* A Windows metafile, replayed as SVG: FOP draws it into the PDF as
            	 * vectors (and its text as text, where it can resolve the font).
            	 * Until 17.1.0 an fo:external-graphic named the .wmf/.emf itself,
            	 * which FOP has no loader for.  @since 17.1.0, CR-011 */
            	Element ifo = document.createElementNS("http://www.w3.org/1999/XSL/Format",
            			"fo:instream-foreign-object");
            	document.appendChild(ifo);
            	sizeGraphic(ifo);
            	ifo.appendChild(document.importNode(metaFileSvg.getDocumentElement(), true));
            	return document;
            }

            Element imageElement  = document.createElementNS("http://www.w3.org/1999/XSL/Format",
			"fo:external-graphic");

            if (src !=null && !src.equals(""))
            {
            	imageElement.setAttribute("src", src);
            } else {
            	log.error("@src missing!");
            }

//            if (id !=null && !id.equals("") )
//            {
//                setAttribute("id", id);
//            }
//
//            if (alt !=null && !alt.equals("") )
//            {
//                setAttribute("alt", alt);
//            }
//
//            if (style !=null && !style.equals("") )
//            {
//                setAttribute("style", style);
//            }
//
            sizeGraphic(imageElement);
//
//            if (hlinkRef !=null && !hlinkRef.equals(""))
//            {
//                linkElement = document.createElement("a");
//
//                setAttribute(linkElement, "href", hlinkRef);
//
//                if (targetFrame !=null && !targetFrame.equals(""))
//                {
//                    setAttribute(linkElement, "target", targetFrame);
//                }
//
//                if (tooltip !=null && !tooltip.equals(""))
//                {
//                    setAttribute(linkElement, "title", tooltip);
//                }
//
//                linkElement.appendChild(imageElement);
//
//                imageElement = linkElement;
//            }

            document.appendChild(imageElement);

            return document;

        } catch (Exception e) {
        	log.error(e.getMessage(), e);
            return null;
        }

    }

	/** content-width / content-height / scaling on an fo:external-graphic or
	 *  fo:instream-foreign-object: the frame the document gives the picture.
	 *  (WordLayoutFixups and TableWriter read these back.)  @since 17.1.0 */
	private void sizeGraphic(Element imageElement) {

            if (dimensions==null) return;

            if (dimensions.width>0)
            {
            	imageElement.setAttribute("content-width",  length(dimensions.width)+dimensions.widthUnit);
            }

            if (dimensions.height>0)
            {
            	imageElement.setAttribute("content-height", length(dimensions.height)+dimensions.heightUnit);
            }

            if (dimensions.width>0 && dimensions.height>0)
            {
            	/* Word draws a picture filling the frame the document declares (wp:extent,
            	 * or the VML shape's width/height), whatever the stored bitmap's own aspect
            	 * ratio: a crop (a:srcRect) or a deliberate stretch makes the two differ.
            	 * XSL-FO's default scaling is "uniform", so where both content-width and
            	 * content-height are given FOP scales by the smaller factor and leaves the
            	 * frame part empty - a 4:3 photograph cropped to 1.9:1 came out 493pt wide
            	 * in Word and 346pt here, and two such pictures then needed a page each.
            	 * 651 of 1737 pictures across 50 documents of a long-document corpus
            	 * declare an extent whose aspect differs from the bitmap's by over 2%.
            	 * Until 17.3.0 the crop itself was not reproduced: the whole bitmap was
            	 * stretched into the frame, the right frame but the wrong picture.  Now the
            	 * image handler crops the bitmap (CR-029, AbstractConversionImageHandler),
            	 * and what remains is stretched into the frame, as Word does.
            	 */
            	imageElement.setAttribute("scaling", "non-uniform");
            }

            if (cropApplied && metaFileSvg == null && crop.pads()
            		&& dimensions.width > 0 && dimensions.height > 0) {
            	/* An edge of a:srcRect which moves out (a negative value) is not in the
            	 * bitmap: Word draws the picture inset in its frame, the rest of the frame
            	 * empty.  So the content box shrinks by that share of the frame and padding
            	 * makes up the difference, keeping the frame's size, which is what the line
            	 * and table sizing read (WordLayoutFixups.pictureWidthPt/HeightPt add the
            	 * padding back).  @since 17.3.0 (CR-029) */
            	double w = lengthInPoints(dimensions.width, dimensions.widthUnit);
            	double h = lengthInPoints(dimensions.height, dimensions.heightUnit);
            	double[] pad = crop.framePadding();
            	imageElement.setAttribute("content-width", length(w * (1 - pad[0] - pad[2])) + "pt");
            	imageElement.setAttribute("content-height", length(h * (1 - pad[1] - pad[3])) + "pt");
            	String[] side = { "padding-left", "padding-top", "padding-right", "padding-bottom" };
            	for (int i = 0; i < 4; i++) {
            		double pt = (i % 2 == 0 ? w : h) * pad[i];
            		if (pt > 0) imageElement.setAttribute(side[i], length(pt) + "pt");
            	}
            }
    }

	/** A picture whose part holds no data (CR-089, class D): not drawn, its frame left empty.  @since 17.3.7 */
	public static final String PICTURE_MISSING = "render.picture.missing";

	protected void handleImageRel(ConversionImageHandler imageHandler, String imgRelId, Part sourcePart) {
	Relationship rel = sourcePart.getRelationshipsPart().getRelationshipByID(imgRelId);
	Part part = null;
	String uri = null;
	boolean ignoreImage = false;
		setID(imgRelId);

		part = sourcePart.getRelationshipsPart().getPart(rel);
		/* a part == null is ok if it is an external image,
		 * and hasn't been loaded (loadExternalTargets == false)
		 * but the relationship can be external,
		 * but the part avaiable (loadExternalTargets == true)
		 */
		if ((part != null) && (!(part instanceof BinaryPart))) {
			log.error("Invalid part type id: " + imgRelId + ", class = " + part.getClass().getName());
			ignoreImage = true;
		} else if (part != null && (((BinaryPart) part).getBuffer() == null || ((BinaryPart) part).getBuffer().limit() == 0)) {
			// a part whose data can't be read (no entry in the package for it), or of no bytes: no picture, its frame
			// left empty, where Word draws a placeholder of its extent, a frame, a red cross and "The picture can't be
			// displayed." (round cr089-brk1, p01 and p02 alike); until 17.3.7 an NPE that lost the whole document
			// (CR-089, class D), and until 17.3.8 a part of no bytes went unreported, FOP drawing its own placeholder
			org.docx4j.convert.out.ConversionReport.warn(log, PICTURE_MISSING, "" + rel.getTarget() + " (the picture's part holds no data; its frame is empty)");
			ignoreImage = true;
		} else if (part == null && forXslFo && rel != null && "External".equalsIgnoreCase(rel.getTargetMode())) {
			// a linked picture in PDF output (CR-089 D3): fetched by docx4j where docx4j.convert.out.images.fetchLinked
			// allows it (http and https, a timeout), else its frame left empty and reported; until 17.3.8 its URL went
			// into the FO, and FOP fetched it as it rendered, whatever its scheme and host, with no timeout.  HTML
			// output is unchanged: the reader's browser fetches it.
			BinaryPart fetched = LinkedPictures.forOutput(rel.getTarget());
			if (fetched == null) ignoreImage = true;
			else part = fetched;
		} else if (part == null && forXslFo) {
			// a picture whose relationship names no part and isn't External - one typed as a hyperlink with an absolute
			// target (which the loader skips), a part not in the package, no relationship at all - in PDF output: its
			// frame left empty and reported, as a part of no data is.  Until 17.3.9 its target went into the FO as the
			// picture's source, and FOP opened it as it rendered, any scheme and host (GHSA-c4jp-qf54-45hf, past the
			// External-only check of GHSA-f54w-7x3c-3fvv).  HTML output is unchanged: the reader's browser fetches it.
			org.docx4j.convert.out.ConversionReport.warn(log, PICTURE_MISSING,
					(rel == null ? imgRelId : rel.getTarget()) + " (the picture's relationship names no part in the package;"
					+ " its frame is empty)");
			ignoreImage = true;
		}
		if (!ignoreImage) {
			cropApplied = forXslFo && crop != null && !crop.isNone()
					&& imageHandler instanceof AbstractConversionImageHandler
					&& ((AbstractConversionImageHandler) imageHandler).cropsPictures();
			// in PDF and HTML output alike (CR-084 phase 4); set by the image handler once it has applied them
			recolourApplied = false;
			if (renderMetafile(imageHandler, rel, (BinaryPart)part)) {
				return; // drawn as SVG, or rasterised through the image handler
			}
			uri = handlePart(imageHandler, this, rel, (BinaryPart)part);
			if (uri != null) {
				this.setSrc(uri);
			}
			if (part != null) this.picturePart = (BinaryPart) part;
		}
	}

	// ------------------------------------------------------- Windows metafiles (CR-011)

	/** Pixels per inch a metafile is rasterised at where SVG is not available. */
	private static final String METAFILE_DPI_PROPERTY = "docx4j.convert.out.metafile.dpi";

	/**
	 * A WMF / EMF / EMF+ picture, drawn rather than handed on as bytes nothing
	 * downstream can decode.
	 *
	 * <p>Word draws every picture; before 17.1.0 docx4j passed a metafile through to
	 * the output untouched, so the HTML named a {@code .wmf}/{@code .emf} a browser
	 * cannot show and the FO named one FOP has no loader for (CR-011 §2).  Now the
	 * bytes are replayed:</p>
	 * <ul>
	 * <li><b>XSL-FO</b>: as SVG in {@code fo:instream-foreign-object}, so the picture
	 *     reaches the PDF as vectors.</li>
	 * <li><b>HTML</b>: as an inline {@code <svg>} where the image handler embeds
	 *     images in the document anyway (a data URI handler), and otherwise as a PNG
	 *     put through that same handler - so a handler which writes files writes a
	 *     {@code .png} beside the others, and the {@code <img>} points at it.</li>
	 * </ul>
	 *
	 * <p>Everything degrades: no SVG provider on the classpath (docx4j-core without
	 * docx4j-export-fo) means a PNG, and a metafile that cannot be drawn at all means
	 * this returns false and the caller emits what it always did - which, for the FO
	 * pathway, is the {@code fo:external-graphic} that
	 * {@code WordLayoutFixups.reserveUnpaintablePictures} converts with ImageMagick or
	 * replaces with a transparent placeholder of the right size.</p>
	 *
	 * @return true if the picture has been dealt with (@src set, or SVG built)
	 * @since 17.1.0
	 */
	private boolean renderMetafile(ConversionImageHandler imageHandler, Relationship rel, BinaryPart part) {

		if (part == null) return false;
		byte[] data = metafileBytes(part);
		if (data == null) return false;

		this.metaFile = part;
		double w = lengthInPoints(dimensions == null ? 0 : dimensions.width,
				dimensions == null ? null : dimensions.widthUnit);
		double h = lengthInPoints(dimensions == null ? 0 : dimensions.height,
				dimensions == null ? null : dimensions.heightUnit);

		if (recolour != null && !recolour.isNone()
				&& imageHandler instanceof AbstractConversionImageHandler) {
			// Word draws a metafile with colour adjustments as a picture at 200 dpi, adjusted, and one
			// without as vectors (CR-084 phase 0 findings section 4; D5): rasterised here, then cropped
			// and adjusted by the image handler as any bitmap is; in HTML output too (phase 4)
			byte[] png = rasterise(data, w, h, crop);
			if (png != null) {
				BinaryPart raster = pngPart(part, png);
				String uri = handlePart(imageHandler, this, rel, raster);
				if (uri != null) {
					this.metaFile = null;
					this.picturePart = raster;
					setSrc(uri);
					return true;
				}
			}
			PictureEffects.report(PictureRecolour.RECOLOUR_VECTOR, part.getPartName() == null ? "" : part.getPartName().getName());
			recolourApplied = false;
		}
		if (forXslFo || inlines(imageHandler)) {
			metaFileSvg = MetafileSvgProvider.toSvg(data, w, h,
					wmlPackage==null ? null : wmlPackage.getFontMapper());
			if (metaFileSvg != null) return true;
		}
		if (forXslFo) {
			// no SVG: leave it to the existing fo:external-graphic fallbacks
			this.metaFile = null;
			return false;
		}

		// HTML, as PNG
		int dpi = org.docx4j.Docx4jProperties.getProperty(METAFILE_DPI_PROPERTY, 96);
		byte[] png = PoiMetafileRenderer.getInstance().toPngBytes(data, dpi);
		if (png == null) {
			this.metaFile = null;
			return false;
		}
		String uri = handlePart(imageHandler, this, rel, pngPart(part, png));
		if (uri == null) {
			this.metaFile = null;
			return false;
		}
		setSrc(uri);
		return true;
	}

	/** The resolution Word's PDF draws a metafile with colour adjustments at (CR-084 phase 0: 533 px for 192 pt) */
	static final int METAFILE_RECOLOUR_DPI = 200;

	/**
	 * The metafile drawn as a PNG at {@link #METAFILE_RECOLOUR_DPI} for the frame it is shown in (w by h points, the
	 * crop's part of it), so that the crop's part is at that resolution; null where it can't be drawn.
	 */
	private byte[] rasterise(byte[] data, double w, double h, PictureCrop crop) {
		PoiMetafileRenderer renderer = PoiMetafileRenderer.getInstance();
		if (!(w > 0) || !(h > 0)) {
			java.awt.geom.Dimension2D size = renderer.getSizeInPoints(data);
			if (size == null) return null;
			w = size.getWidth();
			h = size.getHeight();
		}
		PictureCrop c = crop == null ? PictureCrop.NONE : crop.positive();
		double fw = w / Math.max(0.01, 1 - c.left - c.right), fh = h / Math.max(0.01, 1 - c.top - c.bottom);
		int pw = (int) Math.floor(fw / 72d * METAFILE_RECOLOUR_DPI + 1e-6), ph = (int) Math.floor(fh / 72d * METAFILE_RECOLOUR_DPI + 1e-6);
		if (pw < 1 || ph < 1 || (long) pw * ph > 25_000_000L) return null;
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(pw, ph, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = img.createGraphics();
		try {
			renderer.draw(data, g, new java.awt.geom.Rectangle2D.Double(0, 0, pw, ph),
					wmlPackage == null ? null : wmlPackage.getFontMapper());
		} catch (RuntimeException e) {
			log.warn("A metafile with colour adjustments couldn't be drawn: " + e);
			return null;
		} finally {
			g.dispose();
		}
		try {
			java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
			return javax.imageio.ImageIO.write(img, "png", out) ? out.toByteArray() : null;
		} catch (java.io.IOException e) {
			return null;
		}
	}

	/**
	 * The part's bytes if they are a metafile this build can draw, else null.
	 *
	 * <p>The declared content type is only a hint - Word writes it from the file
	 * extension it was given - so the bytes themselves decide, and a part typed
	 * {@code image/x-emf} holding a PNG is left alone as much as the reverse is
	 * picked up.  The signature is read from the buffer without copying it, so a
	 * document full of JPEGs pays four bytes a picture for the check.</p>
	 */
	private static byte[] metafileBytes(BinaryPart part) {
		try {
			java.nio.ByteBuffer bb = part.getBuffer();
			if (bb == null) return null;
			bb = bb.duplicate();
			int n = Math.min(bb.remaining(), PoiMetafileRenderer.SNIFF_LENGTH);
			if (n < 4) return null;
			byte[] head = new byte[n];
			bb.get(head);
			if (PoiMetafileRenderer.sniff(head) == null) return null;
			return part.getBytes();
		} catch (Exception e) {
			log.warn("Could not read picture bytes: " + e.getMessage());
			return null;
		}
	}

	/** Whether this handler embeds images in the output document rather than writing
	 *  files - in which case an inline &lt;svg&gt; is what it would want. */
	private static boolean inlines(ConversionImageHandler imageHandler) {
		return imageHandler != null && imageHandler.isInline();
	}

	/** The rendered PNG dressed as a part, so it goes through the caller's own
	 *  {@link ConversionImageHandler} - which writes the file, or encodes the data
	 *  URI, exactly as it does for a real PNG in the package. */
	private static BinaryPart pngPart(BinaryPart source, byte[] png) {
		try {
			String name = (source.getPartName() == null)
					? "/word/media/metafile.png"
					: source.getPartName().getName() + ".png";
			BinaryPart p = new BinaryPart(new org.docx4j.openpackaging.parts.PartName(name));
			p.setContentType(new org.docx4j.openpackaging.contenttype.ContentType(
					org.docx4j.openpackaging.contenttype.ContentTypes.IMAGE_PNG));
			p.setBinaryData(png);
			return p;
		} catch (Exception e) {
			log.warn("Could not wrap the rendered metafile: " + e.getMessage());
			return source;
		}
	}

	/** A length as XSL-FO/CSS states it, in points; 0 where it is not stated. */
	/** A length as CSS pixels, 96 an inch (an HTML img's width and height), rounded.  @since 17.3.7 (CR-080 D14) */
	public static long cssPixels(double v, String unit) {
		return Math.round(lengthInPoints(v, unit) * 96d / 72d);
	}

	protected static double lengthInPoints(double v, String unit) {
		if (!(v > 0)) return 0;
		if (unit == null) return v;
		if (unit.equals("pt") || unit.equals("px")) return v; // px: docx4j's 72dpi convention
		if (unit.equals("in")) return v * 72d;
		if (unit.equals("cm")) return v * 72d / 2.54d;
		if (unit.equals("mm")) return v * 72d / 25.4d;
		if (unit.equals("pc")) return v * 12d;
		return v;
	}

	/**
	 * @param imageHandler
	 * @param picture
	 * @param relationship
	 * @param part
	 * @return uri for the image we've saved, or null
	 */
	protected String handlePart(ConversionImageHandler imageHandler, AbstractWordXmlPicture picture, Relationship relationship, BinaryPart binaryPart) {
	String uri = null;
		try {
			uri = imageHandler.handleImage(picture, relationship, binaryPart);
		}
		catch (Docx4JException de) {
			if (relationship != null) {
				log.error("Exception handling image id: " + relationship.getId() + ", target '" + relationship.getTarget() + "': " + de.toString(), de);
			}
			else {
				log.error("Exception handling image: " + de.toString(), de);
			}
		}
		return uri;
	}
	
//	void setAttribute(Node imageElement, String name, String value) {
//		
//		setAttribute( document, imageElement, name, value );
//		
//	}
//	void setAttribute(Document document, Element element, String name, String value) {
//		
//		
//    	org.w3c.dom.Attr tmpAtt = document.createAttribute(name);
//    	tmpAtt.setValue(value);
//    	element.getAttributes().setNamedItem(tmpAtt);
//    	
//    	log.debug("<" + element.getLocalName() + " @"+ name + "=\"" + value);
//		
//	}
	
		
    
    
    
    /**
     * Values as parsed from E10 CSS.
     *
     */
    public class Dimensions {
    	
    	/** @since 17.1.0 a fractional length: Word's wp:extent is in EMU, and rounding it
    	 *  to a whole unit lost up to half a point per picture (an image declared 67.5pt
    	 *  tall came out 67), which moves every line below it. */
    	public double height;
    	public String heightUnit;
    	
    	/** @since 17.1.0 fractional; see {@link #height} */
    	public double width;
    	public String widthUnit;
    	
    //  /**
    //  * If the docx does not explicitly size the
    //  * image, check that it will fit on the page 
    //  */
    // private void ensureFitsPage(ImageInfo imageInfo, PageDimensions page) {
    //
    // 	
//     	CxCy cxcy = BinaryPartAbstractImage.CxCy.scale(imageInfo, page);    
    // 	
//     	if (cxcy.isScaled() ) {
//     		log.info("Scaled to fit page width");
//     		this.setWidth( Math.round(cxcy.getCx()/extentToPixelConversionFactor) );
//     		this.setHeight( Math.round(cxcy.getCy()/extentToPixelConversionFactor) );    
//     		// That gives pixels, which is ok for HTML, but for XSL FO, we want pt or mm etc
//     	}
    // 	
    // }
    	
    }
    
    
    

	// Hyperlink stuff - Only in E20?
	protected String hlinkRef;
	public String getHlinkReference() {
		return this.hlinkRef;
	}
	public void setHlinkReference(String value) {
		this.hlinkRef = value;
	}
	protected String targetFrame;
	public String getTargetFrame() {
		return this.targetFrame;
	}
	public void setTargetFrame(String value) {
		this.targetFrame = value;
	}

    protected String tooltip;
    public String getTooltip() {
		return this.tooltip;
	}
	public void setTooltip(String value) {
		this.tooltip = value;
	}

	// Alt - only in E10?
    protected String alt;
    // / The attribute of the v:shape node which maps to the
    // / 'alt' attribute of and HTML 'img' tag.
    public String getAlt() {
		return this.alt;
	}

	public void setAlt(String value) {
		this.alt = value;
	}

//    private byte[] data;
//    // / <summary>
//    // / The decoded data from the corresponding 'w:bindata'
//    /// node of the Word Document.
//    /// </summary>
//    /// <remarks>
//    /// This property is set by the conversion process.
//    /// </remarks>
//    /// <value>
//    /// </value>
//    /// <id guid="130108bf-d980-4753-b674-4d489acf485c" />
//    /// <owner alias="ROrleth" />
//    public byte[] getData() {
//		return this.data;
//	}
//
//	public void setData(byte[] value) {
//		this.data = value;
//	}

	protected String id;

	// / The identifier of the picture unique only within the scope of
	// / the Word Document.
	public String getID() {
		return this.id;
	}

	public void setID(String value) {
		this.id = value;
	}

    private String src;
    public String getSrc() {
		return this.src;
	}
	public void setSrc(String value) {
		this.src = value;
	}

	
	
    protected String style;
    // / The attribute of the v:shape node which maps to the
    /// 'style' attribute of and HTML 'img' tag.
    public String getStyle() {
		return this.style;
	}

	public void setStyle(String value) {
		this.style = value;
	}

    protected String pType;
    /**
     * The type of the picture as specified by the attribute of the v:shape node 
     * within the Word Document. This value is used as an identifier for a v:type 
     * node, which used to specify 
     * properties of the picture within the Word Document.
     * @return
     */
    public String getPType() {
		return this.pType;
	}

	public void setPType(String value) {
		this.pType = value;
	}
}

