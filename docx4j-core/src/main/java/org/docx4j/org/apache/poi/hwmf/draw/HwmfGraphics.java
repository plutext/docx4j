/* NOTICE: This file has been changed by Plutext Pty Ltd for use in docx4j.
 * The package name has been changed; there may also be other changes.
 *
 * This notice is included to meet the condition in clause 4(b) of the License.
 */

/* ====================================================================
   Licensed to the Apache Software Foundation (ASF) under one or more
   contributor license agreements.  See the NOTICE file distributed with
   this work for additional information regarding copyright ownership.
   The ASF licenses this file to You under the Apache License, Version 2.0
   (the "License"); you may not use this file except in compliance with
   the License.  You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
==================================================================== */

package org.docx4j.org.apache.poi.hwmf.draw;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.TexturePaint;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Dimension2D;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.IndexColorModel;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import org.docx4j.org.apache.poi.common.usermodel.fonts.FontCharset;
import org.docx4j.org.apache.poi.common.usermodel.fonts.FontInfo;
import org.docx4j.org.apache.poi.hwmf.record.HwmfBitmapDib;
import org.docx4j.org.apache.poi.hwmf.record.HwmfBrushStyle;
import org.docx4j.org.apache.poi.hwmf.record.HwmfFill;
import org.docx4j.org.apache.poi.hwmf.record.HwmfFont;
import org.docx4j.org.apache.poi.hwmf.record.HwmfMapMode;
import org.docx4j.org.apache.poi.hwmf.record.HwmfMisc.WmfSetBkMode.HwmfBkMode;
import org.docx4j.org.apache.poi.hwmf.record.HwmfObjectTableEntry;
import org.docx4j.org.apache.poi.hwmf.record.HwmfPenStyle;
import org.docx4j.org.apache.poi.hwmf.record.HwmfPenStyle.HwmfLineDash;
import org.docx4j.org.apache.poi.hwmf.record.HwmfRegionMode;
import org.docx4j.org.apache.poi.hwmf.record.HwmfTernaryRasterOp;
import org.docx4j.org.apache.poi.hwmf.record.HwmfText.WmfExtTextOutOptions;
import org.docx4j.org.apache.poi.hwmf.usermodel.HwmfCharsetAware;
import org.docx4j.org.apache.poi.sl.draw.BitmapImageRenderer;
import org.docx4j.org.apache.poi.sl.draw.DrawFactory;
import org.docx4j.org.apache.poi.sl.draw.DrawFontManager;
import org.docx4j.org.apache.poi.sl.draw.ImageRendererFactory;
import org.docx4j.org.apache.poi.sl.draw.ImageRenderer;
import org.docx4j.org.apache.poi.util.Internal;
import org.docx4j.org.apache.poi.util.LocaleUtil;

public class HwmfGraphics implements HwmfCharsetAware {

    public enum FillDrawStyle {
        NONE(FillDrawStyle::fillNone),
        FILL(HwmfGraphics::fill),
        DRAW(HwmfGraphics::draw),
        FILL_DRAW(FillDrawStyle::fillDraw);

        public final BiConsumer<HwmfGraphics,Shape> handler;

        FillDrawStyle(BiConsumer<HwmfGraphics,Shape> handler) {
            this.handler = handler;
        }

        private static void fillNone(HwmfGraphics g, Shape s) {
        }

        private static void fillDraw(HwmfGraphics g, Shape s) {
            g.fill(s);
            g.draw(s);
        }
    }

    private static final Float[] WEIGHT_MAP = {
        900f, TextAttribute.WEIGHT_ULTRABOLD,
        800f, TextAttribute.WEIGHT_EXTRABOLD,
        750f, TextAttribute.WEIGHT_HEAVY,
        700f, TextAttribute.WEIGHT_BOLD,
        600f, TextAttribute.WEIGHT_DEMIBOLD,
        500f, TextAttribute.WEIGHT_MEDIUM,
        450f, TextAttribute.WEIGHT_SEMIBOLD,
        400f, TextAttribute.WEIGHT_REGULAR,
        300f, TextAttribute.WEIGHT_DEMILIGHT,
        200f, TextAttribute.WEIGHT_LIGHT,
        1f, TextAttribute.WEIGHT_EXTRA_LIGHT
    };

    private static class DxLayout {
        double dx;
        // Spacing at default tracking value of 0
        double pos0;
        // Spacing at second tracking value
        double pos1;
        int beginIndex;
        int endIndex;
    }


    private final List<HwmfDrawProperties> propStack = new LinkedList<>();
    protected HwmfDrawProperties prop;
    protected final Graphics2D graphicsCtx;
    protected final BitSet objectIndexes = new BitSet();
    protected final TreeMap<Integer,HwmfObjectTableEntry> objectTable = new TreeMap<>();
    private final AffineTransform initialAT = new AffineTransform();


    /** Bounding box from the placeable header */
    private final Rectangle2D bbox;
    private Supplier<Charset> charsetProvider = () -> LocaleUtil.CHARSET_1252;

    /**
     * Initialize a graphics context for wmf rendering
     *
     * @param graphicsCtx the graphics context to delegate drawing calls
     * @param bbox the bounding box of the wmf (taken from the placeable header)
     */
    public HwmfGraphics(Graphics2D graphicsCtx, Rectangle2D bbox) {
        this.graphicsCtx = graphicsCtx;
        this.bbox = (Rectangle2D)bbox.clone();
        this.initialAT.setTransform(graphicsCtx.getTransform());
    }

    public HwmfDrawProperties getProperties() {
        if (prop == null) {
            prop = newProperties(null);
        }
        return prop;
    }

    protected HwmfDrawProperties newProperties(HwmfDrawProperties oldProps) {
        return (oldProps == null) ? new HwmfDrawProperties() : new HwmfDrawProperties(oldProps);
    }

    public void draw(Shape shape) {
        flushHeldMask(); // docx4j
        HwmfPenStyle ps = getProperties().getPenStyle();
        if (ps == null) {
            return;
        }
        HwmfLineDash lineDash = ps.getLineDash();
        if (lineDash == HwmfLineDash.NULL) {
            // line is not drawn
            return;
        }

        BasicStroke stroke = getStroke();

        // first draw a solid background line (depending on bkmode)
        // only makes sense if the line is not solid
        if (getProperties().getBkMode() == HwmfBkMode.OPAQUE && (lineDash != HwmfLineDash.SOLID && lineDash != HwmfLineDash.INSIDEFRAME)) {
            graphicsCtx.setStroke(new BasicStroke(stroke.getLineWidth()));
            graphicsCtx.setColor(getProperties().getBackgroundColor().getColor());
            graphicsCtx.draw(shape);
        }

        // then draw the (dashed) line
        graphicsCtx.setStroke(stroke);
        graphicsCtx.setColor(getProperties().getPenColor().getColor());
        graphicsCtx.draw(shape);
        painted(shape); // docx4j
    }

    public void fill(Shape shape) {
        HwmfDrawProperties prop = getProperties();

        flushHeldMask(); // docx4j
        // docx4j: black drawn between a bitmap's two SRCINVERTs is where the bitmap shows (CR-089 phase 10, AV)
        if (maskInvertedBitmaps(shape)) {
            draw(shape);
            return;
        }

        if (prop.getBrushStyle() != HwmfBrushStyle.BS_NULL) {
            Composite old = graphicsCtx.getComposite();
            graphicsCtx.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER));
//            if (prop.getBkMode() == HwmfBkMode.OPAQUE) {
//                graphicsCtx.setPaint(prop.getBackgroundColor().getColor());
//                graphicsCtx.fill(shape);
//            }

            graphicsCtx.setPaint(getFill());
            graphicsCtx.fill(shape);
            graphicsCtx.setComposite(old);
            painted(shape); // docx4j
        }

        draw(shape);
    }

    @SuppressWarnings("MagicConstant")
    protected BasicStroke getStroke() {
        HwmfDrawProperties prop = getProperties();
        HwmfPenStyle ps = prop.getPenStyle();
        // TODO: fix line width calculation
        float width = (float)prop.getPenWidth();
        if (width == 0) {
            width = 1;
        }
        int cap = ps.getLineCap().awtFlag;
        int join = ps.getLineJoin().awtFlag;
        float miterLimit = (float)prop.getPenMiterLimit();
        float[] dashes = ps.getLineDashes();
        boolean dashAlt = ps.isAlternateDash();
        // This value is not an integer index into the dash pattern array.
        // Instead, it is a floating-point value that specifies a linear distance.
        float dashStart = (dashAlt && dashes != null && dashes.length > 1) ? dashes[0] : 0;

        return new BasicStroke(width, cap, join, Math.max(1,miterLimit), dashes, dashStart);
    }

    protected Paint getFill() {
        switch (getProperties().getBrushStyle()) {
        default:
        case BS_INDEXED:
        case BS_PATTERN8X8:
        case BS_DIBPATTERN8X8:
        case BS_MONOPATTERN:
        case BS_NULL: return null;
        case BS_PATTERN:
        case BS_DIBPATTERN:
        case BS_DIBPATTERNPT: return getPatternPaint();
        case BS_SOLID: return getSolidFill();
        case BS_HATCHED: return getHatchedFill();
        case BS_LINEAR_GRADIENT: return getLinearGradient();
        }
    }

    protected Paint getLinearGradient() {
        return null;
    }

    protected Paint getSolidFill() {
        return getProperties().getBrushColor().getColor();
    }

    protected Paint getHatchedFill() {
        HwmfDrawProperties prop = getProperties();
        BufferedImage pattern = getPatternFromLong(
            prop.getBrushHatch().getPattern(),
            prop.getBackgroundColor().getColor(),
            prop.getBrushColor().getColor(),
            prop.getBkMode() == HwmfBkMode.TRANSPARENT
        );
        return new TexturePaint(pattern, new Rectangle(0,0,8,8));
    }

    public static BufferedImage getPatternFromLong(long patternLng, Color background, Color foreground, boolean hasAlpha) {
        final int[] cmap = {background.getRGB(), foreground.getRGB()};
        final IndexColorModel icm = new IndexColorModel(1, 2, cmap, 0, hasAlpha, hasAlpha ? 0 : -1, DataBuffer.TYPE_BYTE);
        final BufferedImage pattern = new BufferedImage(8, 8, BufferedImage.TYPE_BYTE_INDEXED, icm);

        byte[] pt = new byte[64];
        for (int i=0; i<pt.length; i++) {
            pt[i] = (byte)((patternLng >>> i) & 1);
        }
        pattern.getRaster().setDataElements(0, 0, 8, 8, pt);
        return pattern;
    }

    protected Paint getPatternPaint() {
        HwmfDrawProperties prop = getProperties();
        ImageRenderer bb = prop.getBrushBitmap();
        if (bb == null) {
            return null;
        }

        Dimension2D dim = bb.getDimension();
        Rectangle2D rect = new Rectangle2D.Double(0, 0, dim.getWidth(), dim.getHeight());
        rect = prop.getBrushTransform().createTransformedShape(rect).getBounds2D();

        return new TexturePaint(bb.getImage(), rect);
    }

    /**
     * Adds an record of type {@link HwmfObjectTableEntry} to the object table.
     *
     * Every object is assigned the lowest available index-that is, the smallest
     * numerical value-in the WMF Object Table. This binding happens at object creation,
     * not when the object is used.
     * Moreover, each object table index uniquely refers to an object.
     * Indexes in the WMF Object Table always start at 0.
     *
     * @param entry the object table entry
     */
    public void addObjectTableEntry(HwmfObjectTableEntry entry) {
        int objIdx = objectIndexes.nextClearBit(0);
        objectIndexes.set(objIdx);
        objectTable.put(objIdx, entry);
    }

    /**
     * Applies the object table entry
     *
     * @param index the index of the object table entry (0-based)
     *
     * @throws IndexOutOfBoundsException if the index is out of range
     * @throws NoSuchElementException if the entry was deleted before
     */
    public void applyObjectTableEntry(int index) {
        HwmfObjectTableEntry ote = objectTable.get(index);
        if (ote == null) {
            throw new NoSuchElementException("WMF reference exception - object table entry on index "+index+" was deleted before.");
        }
        ote.applyObject(this);
    }

    /**
     * Unsets (deletes) the object table entry for further usage
     *
     * When a META_DELETEOBJECT record (section 2.3.4.7) is received that specifies this
     * object's particular index, the object's resources are released, the binding to its
     * WMF Object Table index is ended, and the index value is returned to the pool of
     * available indexes. The index will be reused, if needed, by a subsequent object
     * created by another Object Record Type record.
     *
     * @param index the index (0-based)
     *
     * @throws IndexOutOfBoundsException if the index is out of range
     */
    public void unsetObjectTableEntry(int index) {
        if (index < 0) {
            throw new IndexOutOfBoundsException("Invalid index: "+index);
        }
        // sometime emfs remove object table entries before they set them
        // so ignore requests, if the table entry doesn't exist
        objectTable.remove(index);
        objectIndexes.clear(index);
    }

    /**
     * Saves the current properties to the stack
     */
    public void saveProperties() {
        final HwmfDrawProperties p = getProperties();
        assert(p != null);
        p.setTransform(graphicsCtx.getTransform());
        p.setClip(graphicsCtx.getClip());
        propStack.add(p);
        prop = newProperties(p);
    }

    /**
     * Restores the properties from the stack
     *
     * @param index if the index is positive, the n-th element from the start is activated.
     *      If the index is negative, the n-th previous element relative to the current properties element is activated.
     */
    public void restoreProperties(int index) {
        if (index == 0) {
            return;
        }
        int stackIndex = index;
        if (stackIndex < 0) {
            int curIdx = propStack.indexOf(getProperties());
            if (curIdx == -1) {
                // the current element is not pushed to the stacked, i.e. it's the last
                curIdx = propStack.size();
            }
            stackIndex = curIdx + index;
        }
        if (stackIndex == -1) {
            // roll to last when curIdx == 0
            stackIndex = propStack.size()-1;
        }

        // The playback device context is restored by popping state information off a stack that was created by
        // prior SAVEDC records
        // ... so because being a stack, we will remove all entries having a greater index than the stackIndex
        for (int i=propStack.size()-1; i>=stackIndex; i--) {
            prop = propStack.remove(i);
        }

        graphicsCtx.setTransform(prop.getTransform());
        graphicsCtx.setClip(prop.getClip());
    }

    /**
     * After setting various window and viewport related properties,
     * the underlying graphics context needs to be adapted.
     * This methods gathers and sets the corresponding graphics transformations.
     */
    public void updateWindowMapMode() {
        Rectangle2D win = getProperties().getWindow();
        Rectangle2D view = getProperties().getViewport();
        HwmfMapMode mapMode = getProperties().getMapMode();
        graphicsCtx.setTransform(getInitTransform());

        switch (mapMode) {
        default:
        case MM_ANISOTROPIC:
            // scale window bounds to output bounds
            if (view != null) {
                graphicsCtx.translate(view.getCenterX(), view.getCenterY());
                graphicsCtx.scale(view.getWidth() / win.getWidth(), view.getHeight() / win.getHeight());
                graphicsCtx.translate(-win.getCenterX(), -win.getCenterY());
            }
            break;
        case MM_ISOTROPIC:
            // TODO: to be validated ...
            // like anisotropic, but use x-axis as reference
            graphicsCtx.translate(bbox.getCenterX(), bbox.getCenterY());
            graphicsCtx.scale(bbox.getWidth()/win.getWidth(), bbox.getWidth()/win.getWidth());
            graphicsCtx.translate(-win.getCenterX(), -win.getCenterY());
            break;
        case MM_LOMETRIC:
        case MM_HIMETRIC:
        case MM_LOENGLISH:
        case MM_HIENGLISH:
        case MM_TWIPS: {
            // TODO: to be validated ...
            GraphicsConfiguration gc = graphicsCtx.getDeviceConfiguration();
            graphicsCtx.transform(gc.getNormalizingTransform());
            graphicsCtx.scale(1./mapMode.scale, -1./mapMode.scale);
            graphicsCtx.translate(-win.getX(), -win.getY());
            break;
        }
        case MM_TEXT:
            // TODO: to be validated ...
            break;
        }
    }

    public void drawString(byte[] text, int length, Point2D reference) {
        drawString(text, length, reference, null, null, null, null, false);
    }

    public void drawString(byte[] text, int length, Point2D reference, Dimension2D scale, Rectangle2D clip, WmfExtTextOutOptions opts, List<Integer> dx, boolean isUnicode) {
        flushHeldMask(); // docx4j
        final HwmfDrawProperties prop = getProperties();

        final AffineTransform at = graphicsCtx.getTransform();
        try {
            at.createInverse();
        } catch (NoninvertibleTransformException e) {
            return;
        }

        final HwmfFont font = prop.getFont();
        if (font == null || text == null || text.length == 0) {
            return;
        }

        final Charset charset = getCharset(font, isUnicode);
        String textString = trimText(charset, text, length);
        if (textString.isEmpty()) {
            return;
        }

        final DrawFontManager fontHandler = DrawFactory.getInstance(graphicsCtx).getFontManager(graphicsCtx);
        final FontInfo fontInfo = fontHandler.getMappedFont(graphicsCtx, font);
        textString = fontHandler.mapFontCharset(graphicsCtx, fontInfo, textString);

        final AttributedString as = new AttributedString(textString);
        addAttributes(as::addAttribute, font, fontInfo);
        final FontRenderContext frc = graphicsCtx.getFontRenderContext();

        calculateDx(textString, dx, font, fontInfo, frc, as);

        LineBreakMeasurer lbm = new LineBreakMeasurer(as.getIterator(), frc);
        TextLayout textLayout = lbm.nextLayout(Integer.MAX_VALUE);

        final double angle = Math.toRadians(-font.getEscapement()/10.);

        // TODO: find out when to use asian align
        boolean useAsianAlign = (opts == null) &&
            textString.codePoints().anyMatch(Character::isIdeographic) &&
            charset.displayName(Locale.ROOT). startsWith("GB");

        final Point2D dst = getRotatedOffset(angle, frc, as, useAsianAlign);
        final Shape clipShape = graphicsCtx.getClip();

        try {
            updateClipping(graphicsCtx, clip, angle, opts);

            // TODO: Check: certain images don't use the reference of the extTextOut, but rely on a moveto issued beforehand
            Point2D moveTo = (reference.distance(0,0) == 0) ? prop.getLocation() : reference;
            graphicsCtx.translate(moveTo.getX(), moveTo.getY());

            graphicsCtx.rotate(angle);
            if (scale != null) {
                graphicsCtx.scale(scale.getWidth() < 0 ? -1 : 1, scale.getHeight() < 0 ? -1 : 1);
            }
            graphicsCtx.scale(at.getScaleX() < 0 ? -1 : 1, at.getScaleY() < 0 ? -1 : 1);
            graphicsCtx.translate(dst.getX(), dst.getY());
            graphicsCtx.setColor(prop.getTextColor().getColor());
            graphicsCtx.drawString(as.getIterator(), 0, 0);
            painted(textLayout.getBounds()); // docx4j

            // move current location to the end of string
            AffineTransform atRev = new AffineTransform();
            atRev.translate(-dst.getX(), -dst.getY());
            if (scale != null) {
                atRev.scale(scale.getWidth() < 0 ? 1 : -1, scale.getHeight() < 0 ? 1 : -1);
            }
            atRev.rotate(-angle);

            Point2D deltaX = new Point2D.Double(textLayout.getBounds().getWidth(), 0);
            Point2D oldLoc = prop.getLocation();
            prop.setLocation(oldLoc.getX() + deltaX.getX(), oldLoc.getY() + deltaX.getY());

        } finally {
            graphicsCtx.setTransform(at);
            graphicsCtx.setClip(clipShape);
        }
    }

    /**
     * The dx array indicate the distance between origins of adjacent character cells.
     * For example, dx[i] logical units separate the origins of character cell i and character cell i + 1.
     * So dx{i] is the complete width of the current char + space to the next character
     *
     * In AWT we have the {@link TextAttribute#TRACKING} attribute, which works very similar.
     * As we don't know (yet) the calculation based on the font size/height, we interpolate
     * between the default tracking and a tracking value of 1
     */
    private void calculateDx(String textString, List<Integer> dx, HwmfFont font, FontInfo fontInfo, FontRenderContext frc, AttributedString as) {
        if (dx == null || dx.isEmpty()) {
            return;
        }
        final List<DxLayout> dxList = new ArrayList<>();

        Map<TextAttribute,Object> fontAtt = new HashMap<>();
        // Font tracking default (= 0)
        addAttributes(fontAtt::put, font, fontInfo);
        final GlyphVector gv0 = new Font(fontAtt).createGlyphVector(frc, textString);
        // Font tracking = 1
        fontAtt.put(TextAttribute.TRACKING, 1);
        final GlyphVector gv1 = new Font(fontAtt).createGlyphVector(frc, textString);

        int beginIndex = 0;
        for (int offset = 0; offset < dx.size(); offset++) {
            if (beginIndex >= textString.length()) {
                break;
            }
            DxLayout dxLayout = new DxLayout();
            dxLayout.dx = dx.get(offset);
            dxLayout.pos0 = gv0.getGlyphPosition(offset).getX();
            dxLayout.pos1 = gv1.getGlyphPosition(offset).getX();
            dxLayout.beginIndex = beginIndex;
            dxLayout.endIndex = textString.offsetByCodePoints(beginIndex, 1);
            dxList.add(dxLayout);

            beginIndex = dxLayout.endIndex;
        }

        // Calculate the linear (y ~= Tracking setting / x ~= character spacing / target value)
        // y = m * x + n
        // y = ((y2-y1)/(x2-x1))x + ((y1x2-y2x1)/(x2-x1))

        DxLayout dx0 = null;
        for (DxLayout dx1 : dxList) {
            if (dx0 != null) {
                // Default Tracking = 0 (y1)
                double y1 = 0, x1 = dx1.pos0-dx0.pos0;
                // Second Tracking = 1 (y2)
                double y2 = 1, x2 = dx1.pos1-dx0.pos1;
                double track = ((y2-y1)/(x2-x1))*dx0.dx + ((y1*x2-y2*x1)/(x2-x1));
                as.addAttribute(TextAttribute.TRACKING, (float)track, dx0.beginIndex, dx0.endIndex);
            }
            dx0 = dx1;
        }
    }

    private void addAttributes(BiConsumer<TextAttribute,Object> attributes, HwmfFont font, FontInfo fontInfo) {
        String typeface = fontInfo.getTypeface();
        Map<TextAttribute,Object> att = new HashMap<>();
        att.put(TextAttribute.FAMILY, typeface);
        att.put(TextAttribute.SIZE, getFontHeight(font));

        if (font.isStrikeOut()) {
            att.put(TextAttribute.STRIKETHROUGH, TextAttribute.STRIKETHROUGH_ON);
        }
        if (font.isUnderline()) {
            att.put(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON);
        }
        if (font.isItalic()) {
            att.put(TextAttribute.POSTURE, TextAttribute.POSTURE_OBLIQUE);
        }
        // convert font weight to awt font weight - usually a font weight of 400 is regarded as regular
        final int fw = font.getWeight();
        Float awtFW = TextAttribute.WEIGHT_REGULAR;
        for (int i=0; i<WEIGHT_MAP.length; i+=2) {
            if (fw >= WEIGHT_MAP[i]) {
                awtFW = WEIGHT_MAP[i+1];
                break;
            }
        }
        att.put(TextAttribute.WEIGHT, awtFW);

        /* docx4j: the base font comes from the DrawFontManager, not from new Font(att).
         * The manager is what knows docx4j's font substitution - a metafile names its
         * fonts by GDI face name ("Calibri", "Times New Roman"), which are document font
         * names - and it is also where POI's own guard against AWT's Dialog fallback
         * lives (DrawFontManagerDefault.createAWTFont).  Building the font from the
         * attribute map alone bypassed both: AWT does not know the face, the family
         * degrades to Dialog, and that is the family Batik writes into the SVG and FOP
         * cannot resolve.  See CR-001, non-embedded fonts. */
        att.put(TextAttribute.FONT, awtFont(fontInfo, getFontHeight(font),
                awtFW.floatValue() >= TextAttribute.WEIGHT_BOLD.floatValue(), font.isItalic()));

        att.forEach(attributes);
    }

    /**
     * The AWT font for this metafile font, through the {@link DrawFontManager} installed
     * on the graphics context; the font the attributes alone describe if that fails.
     *
     * <p>docx4j addition (CR-001, non-embedded fonts).</p>
     */
    private Font awtFont(FontInfo fontInfo, double size, boolean bold, boolean italic) {
        String typeface = fontInfo.getTypeface();
        try {
            DrawFontManager fontHandler = DrawFactory.getInstance(graphicsCtx).getFontManager(graphicsCtx);
            Font f = fontHandler.createAWTFont(graphicsCtx, fontInfo, size, bold, italic);
            if (f != null) {
                return f;
            }
        } catch (Throwable t) {
            // a font manager which cannot answer must not take the picture down
        }
        Map<TextAttribute,Object> att = new HashMap<>();
        att.put(TextAttribute.FAMILY, typeface);
        att.put(TextAttribute.SIZE, size);
        if (bold) att.put(TextAttribute.WEIGHT, TextAttribute.WEIGHT_BOLD);
        if (italic) att.put(TextAttribute.POSTURE, TextAttribute.POSTURE_OBLIQUE);
        return new Font(att);
    }

    private double getFontHeight(HwmfFont font) {
        // see HwmfFont#height for details
        double fontHeight = font.getHeight();
        if (fontHeight == 0) {
            return 12;
        } else if (fontHeight < 0) {
            return -fontHeight;
        } else {
            // TODO: fix font height calculation
            // the height is given as font size + ascent + descent
            // as an approximation we reduce the height by a static factor
            return fontHeight*3/4;
        }
    }

    private Charset getCharset(HwmfFont font, boolean isUnicode) {
        if (isUnicode) {
            return StandardCharsets.UTF_16LE;
        }

        FontCharset fc = font.getCharset();
        if (fc == FontCharset.DEFAULT || fc == null) {
            return charsetProvider.get();
        }

        Charset charset = fc.getCharset();
        return (charset == null) ? charsetProvider.get() : charset;
    }

    @Override
    public void setCharsetProvider(Supplier<Charset> provider) {
        charsetProvider = provider;
    }

    private String trimText(Charset charset, byte[] text, int length) {

        int trimLen;
        for (trimLen=0; trimLen<text.length; trimLen+=2) {
            if (trimLen == text.length-1) {
                if (text[trimLen] != 0) {
                    trimLen++;
                }
                break;
            } else if ((text[trimLen] == -1 && text[trimLen+1] == -1) ||
                    ((text[trimLen] & 0xE0) == 0 && text[trimLen+1] == 0)) {
                break;
            }
        }

        String textString = new String(text, 0, trimLen, charset);
        textString = textString.substring(0, Math.min(textString.length(), length));
        // docx4j: a string counted in bytes in a double-byte code page decodes to fewer chars than its
        // bytes, so the cut above, at the count, kept the record's padding: a NUL, which SVG cannot carry
        // (the inspector's rule too: InspectImages.line drops trailing NULs, a record's padding, decoded)
        int end = textString.length();
        while (end > 0 && textString.charAt(end - 1) == 0) {
            end--;
        }
        return textString.substring(0, end);
    }

    private void updateHorizontalAlign(AffineTransform tx, TextLayout layout, boolean useAsianAlign) {
        // TODO: using prop.getTextAlignAsian doesn't look good ...
        switch (prop.getTextAlignLatin()) {
            default:
            case LEFT:
                break;
            case CENTER:
                tx.translate(-layout.getBounds().getWidth() / 2., 0);
                break;
            case RIGHT:
                tx.translate(-layout.getAdvance(), 0);
                break;
        }
    }

    private void updateVerticalAlign(AffineTransform tx, TextLayout layout, boolean useAsianAlign) {
        // TODO: check min/max orientation
        switch (useAsianAlign ? prop.getTextVAlignAsian() : prop.getTextVAlignLatin()) {
            case TOP:
                tx.translate(0, layout.getAscent());
                break;
            default:
            case BASELINE:
                break;
            case BOTTOM:
                tx.translate(0, -(layout.getBounds().getHeight()-layout.getDescent()));
                break;
        }
    }

    private void updateClipping(Graphics2D graphicsCtx, Rectangle2D clip, double angle, WmfExtTextOutOptions opts) {
        if (clip == null || clip.getBounds2D().isEmpty()) {
            return;
        }

        final AffineTransform at = graphicsCtx.getTransform();

        graphicsCtx.translate(-clip.getCenterX(), -clip.getCenterY());
        graphicsCtx.rotate(angle);
        graphicsCtx.translate(clip.getCenterX(), clip.getCenterY());
        if (prop.getBkMode() == HwmfBkMode.OPAQUE && opts.isOpaque()) {
            graphicsCtx.setPaint(prop.getBackgroundColor().getColor());
            graphicsCtx.fill(clip);
        }
        if (opts.isClipped()) {
            graphicsCtx.setClip(clip);
        }

        graphicsCtx.setTransform(at);
    }

    private Point2D getRotatedOffset(double angle, FontRenderContext frc, AttributedString as, boolean useAsianAlign) {
        final TextLayout layout = new TextLayout(as.getIterator(), frc);
        final AffineTransform tx = new AffineTransform();
        updateHorizontalAlign(tx, layout, useAsianAlign);
        updateVerticalAlign(tx, layout, useAsianAlign);

        tx.rotate(angle);
        Point2D src = new Point2D.Double();
        return tx.transform(src, null);
    }

    public void drawImage(BufferedImage img, Rectangle2D srcBounds, Rectangle2D dstBounds) {
        drawImage(new BufferedImageRenderer(img), srcBounds, dstBounds);
    }

    public void drawImage(ImageRenderer img, Rectangle2D srcBounds, Rectangle2D dstBounds) {
        HwmfDrawProperties prop = getProperties();
        final HwmfTernaryRasterOp rop = prop.getRasterOp3();

        // docx4j: a mask kept for its picture (see pairInvertedBitmaps): this is the picture, or the mask is drawn
        if (heldMask != null) {
            HeldMask m = heldMask;
            heldMask = null;
            if (rop == HwmfTernaryRasterOp.SRCPAINT && img != null && !srcBounds.isEmpty() && maskPairs.get(m.record) == currentRecord) {
                BufferedImage picture = img.getImage();
                if (picture != null && !isPlaceholder(picture)) {
                    // the picture where its mask is black; the mask's white leaves what is there (d OR 0, the
                    // picture being black there)
                    drawBitmap(new BufferedImageRenderer(maskedBy(picture, srcBounds, m.image, m.src)), srcBounds, dstBounds, null, null);
                    // (a picture black all over paints only black, under which a later SRCAND finds nothing lighter)
                    if (!allBlack(picture)) painted(normalizeRect(dstBounds));
                    return;
                }
            }
            drawHeldMask(m);
        }

        if (srcBounds.isEmpty()) {
            return;
        }

        // docx4j (CR-089 phase 10, AV): a bitmap is drawn with no composite that needs what lies beneath it.  POI drew
        // SRCINVERT with AlphaComposite.SRC_IN and SRCAND with AlphaComposite.SRC, which Batik's SVGGraphics2D writes
        // as filters on BackgroundImage (over a white flood), and FOP draws those by rasterising everything beneath
        // each bitmap, bitmap upon bitmap.  Instead, what each operation leaves alone is not drawn: black for
        // SRCINVERT (d XOR 0) and SRCPAINT (d OR 0), white for SRCAND (d AND 1); the rest of the bitmap is drawn as
        // it is, which is exact over black for the first two and over white for SRCAND.  And the two idioms that
        // show a bitmap through a mask are drawn as the bitmap, masked: see pairInvertedBitmaps.
        PendingInvert closing = null;
        boolean invertedAlone = false;
        if (rop == HwmfTernaryRasterOp.SRCINVERT && img != null) {
            Object role = (invertPairs == null) ? null : invertPairs.get(currentRecord);
            if (role == PAIR_FIRST) {
                // drawn at its second SRCINVERT, where black was drawn in between
                pendingInverts.add(new PendingInvert(currentRecord, deviceBounds(dstBounds)));
                return;
            }
            closing = (role == null) ? null : takePending(role);
            invertedAlone = (closing == null);
        } else if (!pendingInverts.isEmpty() && maskInvertedBitmaps(rop, img, srcBounds, dstBounds)) {
            return;
        } else if (rop == HwmfTernaryRasterOp.SRCAND && img != null && maskPairs != null && maskPairs.containsKey(currentRecord)) {
            // a mask whose picture (SRCPAINT, to the same place) comes next: kept for it, where it is black and white
            BufferedImage mask = ownImage(img);
            BufferedImage drawn = img.getImage();
            if (mask != null && drawn != null && isBlackAndWhite(mask)) {
                heldMask = new HeldMask(currentRecord, mask, drawn, srcBounds, dstBounds, graphicsCtx.getTransform(), graphicsCtx.getClip());
                return;
            }
        }

        // handle raster op
        // currently the raster op as described in https://docs.microsoft.com/en-us/windows/desktop/gdi/ternary-raster-operations
        // are not supported, as we would need to extract the destination image area from the underlying buffered image
        // and therefore would make it mandatory that the graphics context must be from a buffered image
        // furthermore I doubt the purpose of bitwise image operations on non-black/white images
        switch (rop) {
            case D:
                // keep destination, i.e. do nothing
                break;
            case PATCOPY:
                graphicsCtx.setPaint(getFill());
                graphicsCtx.fill(dstBounds);
                painted(normalizeRect(dstBounds)); // docx4j
                break;
            case BLACKNESS:
                graphicsCtx.setPaint(Color.BLACK);
                graphicsCtx.fill(dstBounds);
                painted(normalizeRect(dstBounds)); // docx4j
                break;
            case WHITENESS:
                graphicsCtx.setPaint(Color.WHITE);
                graphicsCtx.fill(dstBounds);
                painted(normalizeRect(dstBounds)); // docx4j
                break;
            default:
            case SRCAND:
            case SRCCOPY:
            case SRCINVERT:
            case SRCPAINT:
                if (img == null) {
                    return;
                }
                if (closing != null) {
                    drawInvertedPair(closing, img, srcBounds, dstBounds);
                    painted(normalizeRect(dstBounds));
                } else if (invertedAlone) {
                    // on its own: black leaves what it is drawn on as it was (d XOR 0 = d), and over black the
                    // bitmap is itself, which is how an icon is drawn after its mask (SRCAND, then SRCINVERT)
                    BufferedImage bi = img.getImage();
                    drawBitmap(bi == null ? img : new BufferedImageRenderer(withoutBlack(bi)), srcBounds, dstBounds, null, null);
                    painted(normalizeRect(dstBounds));
                } else if (rop == HwmfTernaryRasterOp.SRCAND) {
                    // white leaves what it is drawn on as it was (d AND 1 = d); the rest is itself over what has
                    // been painted, and nearly black over nothing (see drawAnd).  It paints nothing lighter than
                    // what was there, so it does not count as painting.
                    BufferedImage bi = img.getImage();
                    if (bi == null) {
                        drawBitmap(img, srcBounds, dstBounds, null, null);
                    } else {
                        drawAnd(bi, srcBounds, dstBounds);
                    }
                } else if (rop == HwmfTernaryRasterOp.SRCPAINT) {
                    // black leaves what it is drawn on as it was (d OR 0 = d); over black the rest is itself (over
                    // white, GDI leaves white).  A bitmap that could not be read is not drawn: its placeholder
                    // lay hidden under the white of the SRCAND that follows a SRCPAINT.
                    BufferedImage bi = img.getImage();
                    if (!isPlaceholder(bi)) {
                        drawBitmap(bi == null ? img : new BufferedImageRenderer(withoutBlack(bi)), srcBounds, dstBounds, null, null);
                    }
                    // what it may have painted (white, for the picture a SRCAND brings next): its whole place,
                    // unless it is black all over and paints nothing (one that could not be read is taken to paint)
                    if (bi == null || isPlaceholder(bi) || !allBlack(bi)) {
                        painted(normalizeRect(dstBounds));
                    }
                } else {
                    Color ground = (prop.getBkMode() == HwmfBkMode.OPAQUE) ? prop.getBackgroundColor().getColor() : null;
                    drawBitmap(img, srcBounds, dstBounds, null, ground);
                    painted(normalizeRect(dstBounds));
                }
                break;
        }

    }

    /**
     * docx4j: the bitmap drawn (as SRCCOPY), inside the clip if there is one, over the ground colour if there is one;
     * POI's code, out of drawImage
     */
    private void drawBitmap(ImageRenderer img, Rectangle2D srcBounds, Rectangle2D dstBounds, Shape clip, Color ground) {
        final Shape oldClip = graphicsCtx.getClip();
        final AffineTransform oldTrans = graphicsCtx.getTransform();

        // add clipping in case of a source subimage, i.e. a clipped source image
        // some dstBounds are horizontal or vertical flipped, so we need to normalize the images
        Rectangle2D normBounds = normalizeRect(dstBounds);
        // graphicsCtx.clip(normBounds);
        if (clip != null) {
            graphicsCtx.clip(clip);
        }

        if (ground != null) {
            Paint oldPaint = graphicsCtx.getPaint();
            graphicsCtx.setPaint(ground);
            graphicsCtx.fill(dstBounds);
            graphicsCtx.setPaint(oldPaint);
        }

        graphicsCtx.translate(normBounds.getCenterX(), normBounds.getCenterY());
        graphicsCtx.scale(Math.signum(dstBounds.getWidth()), Math.signum(dstBounds.getHeight()));
        graphicsCtx.translate(-normBounds.getCenterX(), -normBounds.getCenterY());

        // this is similar to drawing bitmaps with a clipping
        // see {@link BitmapImageRenderer#drawImage(Graphics2D,Rectangle2D,Insets)}
        // the difference is, that clippings are 0-based, whereas the srcBounds are absolute in the user-space
        // of the referenced image and can be also negative
        Composite old = graphicsCtx.getComposite();
        graphicsCtx.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER));

        boolean useDeviceBounds = (img instanceof HwmfImageRenderer);

        img.drawImage(graphicsCtx, normBounds,
              getSubImageInsets(srcBounds, useDeviceBounds ? img.getNativeBounds() : img.getBounds()));
        graphicsCtx.setComposite(old);

        graphicsCtx.setTransform(oldTrans);
        graphicsCtx.setClip(oldClip);
    }

    /*
     * docx4j (CR-089 phase 10, AV): the masked-bitmap idiom.
     *
     * A metafile draws a bitmap in a shape, or through a mask, with no clip: SRCINVERT the bitmap (d XOR b), draw
     * black where the bitmap is to show (a filled shape, a SRCAND of a mask bitmap, BLACKNESS, or DPa with a black
     * brush), SRCINVERT the same bitmap again.  Where black was drawn the result is the bitmap (0 XOR b); elsewhere
     * it is what was there (d XOR b XOR b).  So the pair is drawn once, at its second SRCINVERT, as the bitmap
     * clipped to the black drawn in between (or with the mask bitmap's white made transparent); the black itself
     * is not drawn, but for any of it outside the bitmap.  Anything else drawn in between is drawn as it comes.
     */

    /*
     * docx4j: the other masked-bitmap idiom.  SRCAND a mask (black where the picture is to show: d AND 0 = black
     * there, d elsewhere), then SRCPAINT the picture to the same place (black where it is not to show: 0 OR p = the
     * picture, d OR 0 = d).  The pair is drawn once, at the SRCPAINT, as the picture with its mask's white made
     * transparent; the black the mask would leave is not drawn.  The mask is kept until then; anything drawn first
     * (which the idiom does not do) draws the mask as a SRCAND on its own, and then the picture is one on its own.
     */

    /** The SRCAND records that are a mask, and each one's SRCPAINT; or null where there are none */
    private Map<Object,Object> maskPairs;
    /** A mask played, whose picture is to come */
    private HeldMask heldMask;

    private static final class HeldMask {
        final Object record;
        /** the mask in its own black and white */
        final BufferedImage image;
        /** the mask as it is drawn on its own */
        final BufferedImage drawn;
        final Rectangle2D src, dst;
        final AffineTransform transform;
        final Shape clip;

        HeldMask(Object record, BufferedImage image, BufferedImage drawn, Rectangle2D src, Rectangle2D dst, AffineTransform transform, Shape clip) {
            this.record = record;
            this.image = image;
            this.drawn = drawn;
            this.src = (Rectangle2D)src.clone();
            this.dst = (Rectangle2D)dst.clone();
            this.transform = transform;
            this.clip = clip;
        }
    }

    /** docx4j: a mask kept for its picture is drawn after all (as a SRCAND on its own), where something else is drawn first */
    protected void flushHeldMask() {
        if (heldMask != null) {
            HeldMask m = heldMask;
            heldMask = null;
            drawHeldMask(m);
        }
    }

    private void drawHeldMask(HeldMask m) {
        AffineTransform at = graphicsCtx.getTransform();
        Shape clip = graphicsCtx.getClip();
        graphicsCtx.setTransform(m.transform);
        graphicsCtx.setClip(m.clip);
        drawAnd(m.drawn, m.src, m.dst);
        graphicsCtx.setTransform(at);
        graphicsCtx.setClip(clip);
    }

    private boolean isPlaceholder(BufferedImage image) {
        HwmfBitmapDib dib = currentBitmap();
        return dib != null && dib.isPlaceholder(image);
    }

    /** The bitmap record's own bitmap, where the record being played is one */
    private HwmfBitmapDib currentBitmap() {
        if (currentRecord instanceof HwmfFill.WmfStretchDib) {
            return ((HwmfFill.WmfStretchDib)currentRecord).getBitmap();
        } else if (currentRecord instanceof HwmfFill.WmfDibStretchBlt) {
            return ((HwmfFill.WmfDibStretchBlt)currentRecord).getTarget();
        }
        return null;
    }

    /**
     * docx4j: a mask's own black and white.  A 1-bit bitmap comes to drawImage in the pen's colour and the
     * background's (black and black, until the metafile sets them): as a mask it is read in the DIB's own two
     * colours.  (Drawn on its own it is still drawn as it comes.)
     */
    private BufferedImage ownImage(ImageRenderer img) {
        HwmfBitmapDib dib = currentBitmap();
        if (dib != null && dib.isMonochrome() && dib.hasBMPData()) {
            BufferedImage bi = dib.getImage();
            if (bi != null) return bi;
        }
        return img.getImage();
    }

    /**
     * docx4j: the image of a META_DIBBITBLT or META_DIBSTRETCHBLT record's bitmap.  A 1-bit bitmap whose colour table
     * is black then white is drawn in the device context's colours, its 0 bits the text colour and its 1 bits the
     * background colour (white until it is set, as a device context's is; POI's properties begin black), both opaque;
     * any other in its own colours.  So Word draws them (round cr089-av1, D1 to E5).
     * @since 17.3.8
     */
    public BufferedImage monochromeImage(HwmfBitmapDib dib) {
        if (!dib.isBlackThenWhite()) {
            return dib.getImage();
        }
        HwmfDrawProperties prop = getProperties();
        Color background = prop.isBackgroundColorSet() ? prop.getBackgroundColor().getColor() : Color.WHITE;
        return dib.getImage(prop.getTextColor().getColor(), background);
    }

    private static boolean isBlackAndWhite(BufferedImage img) {
        final int w = img.getWidth(), h = img.getHeight();
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            img.getRGB(0, y, w, 1, row, 0, w);
            for (int x = 0; x < w; x++) {
                if (!isWhite(row[x]) && (row[x] & 0xFFFFFF) != 0) return false;
            }
        }
        return true;
    }

    /*
     * docx4j: SRCAND onto nothing.  Word plays a metafile's raster operations onto a surface of its own that begins
     * nearly black, (13,11,12), and leaves see-through whatever is still that colour at the end (rounds cr089-av1, L1
     * to L9).  OR and XOR against it give the bitmap itself, its black see-through, which is how SRCPAINT and
     * SRCINVERT are drawn here anyway.  AND against it gives (13 AND r, 11 AND g, 12 AND b): a coloured bitmap ANDed
     * onto nothing comes out nearly black wherever it is not white, and so it is drawn here, where nothing has been
     * painted beneath it.  What has been painted is kept as the bounding rectangles (in device space) of everything
     * drawn opaque: fills, strokes, text, bitmaps, pattern blts; a SRCPAINT's whole place too, since it may have
     * painted white for the picture a SRCAND brings next.  Over those a SRCAND's bitmap is drawn in its own colours
     * (exact over white).  Only a picture that has a SRCAND bitmap keeps them.
     */

    /** Word's surface before anything is drawn on it */
    private static final int KEY_R = 13, KEY_G = 11, KEY_B = 12;
    /** More painted rectangles than this are merged into the one that bounds them all */
    private static final int PAINTED_RECTANGLES = 64;

    /** Whether the picture has a SRCAND bitmap, so that what is painted matters; false where its records were not looked at */
    private boolean trackPainted;
    private final List<Rectangle2D> paintedRectangles = new ArrayList<>();

    /** docx4j: something opaque has been drawn in the shape (in the graphics context's user space) */
    protected void painted(Shape shape) {
        if (!trackPainted || shape == null) return;
        Rectangle2D r = graphicsCtx.getTransform().createTransformedShape(shape).getBounds2D();
        if (r.isEmpty()) return;
        for (int i = paintedRectangles.size() - 1; i >= 0; i--) {
            Rectangle2D p = paintedRectangles.get(i);
            if (p.contains(r)) return;
            if (r.contains(p)) paintedRectangles.remove(i);
        }
        paintedRectangles.add(r);
        if (paintedRectangles.size() > PAINTED_RECTANGLES) {
            Rectangle2D all = paintedRectangles.get(0);
            for (Rectangle2D p : paintedRectangles) all = all.createUnion(p);
            paintedRectangles.clear();
            paintedRectangles.add(all);
        }
    }

    /** docx4j: a SRCAND bitmap: its white left alone, the rest in its colours over what has been painted and nearly black over nothing */
    private void drawAnd(BufferedImage bi, Rectangle2D srcBounds, Rectangle2D dstBounds) {
        Shape over = null;
        boolean nothingBeneath = false;
        if (trackPainted) {
            Rectangle2D dst = deviceBounds(dstBounds);
            double inset = Math.min(0.01, Math.min(dst.getWidth(), dst.getHeight()) / 4);
            Rectangle2D inner = new Rectangle2D.Double(dst.getX() + inset, dst.getY() + inset, dst.getWidth() - 2*inset, dst.getHeight() - 2*inset);
            boolean covered = false;
            List<Rectangle2D> under = null;
            for (Rectangle2D p : paintedRectangles) {
                if (p.contains(inner)) {
                    covered = true;
                    break;
                }
                if (p.intersects(inner)) {
                    if (under == null) under = new ArrayList<>();
                    under.add(p);
                }
            }
            if (!covered) {
                nothingBeneath = true;
                if (under != null) {
                    Area painted = new Area();
                    for (Rectangle2D p : under) painted.add(new Area(p));
                    Area bare = new Area(inner);
                    bare.subtract(painted);
                    if (bare.isEmpty()) {
                        nothingBeneath = false;
                    } else {
                        try {
                            over = graphicsCtx.getTransform().createInverse().createTransformedShape(painted);
                        } catch (NoninvertibleTransformException e) {
                            over = null;
                        }
                    }
                }
            }
        }
        if (nothingBeneath) {
            drawBitmap(new BufferedImageRenderer(andedOntoNothing(bi)), srcBounds, dstBounds, null, null);
            if (over == null) return;
        }
        drawBitmap(new BufferedImageRenderer(withoutWhite(bi)), srcBounds, dstBounds, over, null);
    }

    /** docx4j: the image as SRCAND leaves it on Word's bare surface: each colour ANDed with the surface's, what is left the surface's colour (white, say) see-through */
    static BufferedImage andedOntoNothing(BufferedImage img) {
        final int w = img.getWidth(), h = img.getHeight();
        final int key = (KEY_R << 16) | (KEY_G << 8) | KEY_B;
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            img.getRGB(0, y, w, 1, row, 0, w);
            for (int x = 0; x < w; x++) {
                int anded = row[x] & key;
                row[x] = ((row[x] >>> 24) == 0 || anded == key) ? 0 : (0xFF000000 | anded);
            }
            out.setRGB(0, y, w, 1, row, 0, w);
        }
        return out;
    }

    /** docx4j: the image with its white pixels transparent (the image itself where it has none) */
    static BufferedImage withoutWhite(BufferedImage img) {
        final int w = img.getWidth(), h = img.getHeight();
        BufferedImage out = null;
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            img.getRGB(0, y, w, 1, row, 0, w);
            boolean changed = false;
            for (int x = 0; x < w; x++) {
                if ((row[x] >>> 24) != 0 && (row[x] & 0xFFFFFF) == 0xFFFFFF) {
                    row[x] = 0;
                    changed = true;
                }
            }
            if (changed && out == null) {
                out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                for (int yy = 0; yy < y; yy++) {
                    int[] above = img.getRGB(0, yy, w, 1, null, 0, w);
                    out.setRGB(0, yy, w, 1, above, 0, w);
                }
            }
            if (out != null) out.setRGB(0, y, w, 1, row, 0, w);
        }
        return out == null ? img : out;
    }

    /** In invertPairs: the record is the first SRCINVERT of a pair (the second's value is the first record) */
    private static final Object PAIR_FIRST = new Object();

    /** Above this many path segments, a pair's black shapes are not merged into one clip (each clips the bitmap in turn) */
    private static final int MASK_UNION_SEGMENTS = 20_000;

    /** The SRCINVERT records which are one of a pair, or null where the records were not looked at */
    private Map<Object,Object> invertPairs;
    /** The record being played, where the picture says */
    private Object currentRecord;
    /** The pairs whose first SRCINVERT has been played and whose second hasn't */
    private final List<PendingInvert> pendingInverts = new ArrayList<>();

    private static final class PendingInvert {
        final Object first;
        /** where the bitmap goes, in the graphics context's device space */
        final Rectangle2D dst;
        /** the black shapes drawn since */
        final List<MaskShape> shapes = new ArrayList<>();
        int segments;
        /** a mask bitmap drawn with SRCAND over the same place since, and the part of it used */
        BufferedImage mask;
        Rectangle2D maskSrc;

        PendingInvert(Object first, Rectangle2D dst) {
            this.first = first;
            this.dst = dst;
        }
    }

    /** A black shape drawn between a bitmap's two SRCINVERTs, or between those of several bitmaps */
    private static final class MaskShape {
        /** in the graphics context's device space */
        final Shape shape;
        /** the pairs it was drawn between which are still to be drawn */
        int pending;
        /** where the bitmaps of those drawn went */
        final List<Shape> bitmaps = new ArrayList<>();

        MaskShape(Shape shape) {
            this.shape = shape;
        }
    }

    /**
     * docx4j: finds the bitmaps drawn twice with SRCINVERT (the same bitmap, the same part of it, to the same place),
     * which is the masked-bitmap idiom; drawImage then draws each pair once.  A picture calls this with its records
     * before it plays them, and {@link #setCurrentRecord(Object)} with each as it is played; without it every
     * SRCINVERT is drawn as one on its own.
     *
     * @param records the picture's records, in order
     * @since 17.3.8
     */
    public void pairInvertedBitmaps(Iterable<?> records) {
        Map<Object,Object> pairs = null;
        List<Object[]> open = null;
        Map<Object,Object> masks = null;
        Object lastAnd = null;
        Rectangle2D lastAndDst = null;
        for (Object r : records) {
            HwmfBitmapDib bitmap;
            Rectangle2D src, dst;
            HwmfTernaryRasterOp op;
            if (r instanceof HwmfFill.WmfStretchDib) {
                HwmfFill.WmfStretchDib sd = (HwmfFill.WmfStretchDib)r;
                op = sd.getRasterOperation();
                bitmap = sd.getBitmap();
                if (bitmap != null && !bitmap.isValid()) bitmap = null;
                src = sd.getSrcBounds();
                dst = sd.getDstBounds();
            } else if (r instanceof HwmfFill.WmfDibStretchBlt) {
                HwmfFill.WmfDibStretchBlt sb = (HwmfFill.WmfDibStretchBlt)r;
                op = sb.getRasterOperation();
                bitmap = sb.getTarget();
                src = sb.getSrcBounds();
                dst = sb.getDstBounds();
            } else {
                continue;
            }
            if (bitmap != null && !bitmap.hasBMPData()) bitmap = null;

            // a SRCAND and the SRCPAINT that is the next bitmap record, to the same place: a mask and its picture
            if (op == HwmfTernaryRasterOp.SRCPAINT && bitmap != null && lastAnd != null && samePlace(lastAndDst, dst)) {
                if (masks == null) masks = new IdentityHashMap<>();
                masks.put(lastAnd, r);
            }
            if (op == HwmfTernaryRasterOp.SRCAND && bitmap != null) {
                trackPainted = true;
                lastAnd = r;
                lastAndDst = dst;
            } else {
                lastAnd = null;
            }

            if (op != HwmfTernaryRasterOp.SRCINVERT || bitmap == null) continue;
            if (open == null) open = new ArrayList<>();
            Object first = null;
            for (int i = 0; i < open.size(); i++) {
                Object[] o = open.get(i);
                if (o[0].getClass() == r.getClass() && dst.equals(o[3]) && src.equals(o[2]) && bitmap.sameAs((HwmfBitmapDib)o[1])) {
                    first = o[0];
                    open.remove(i);
                    break;
                }
            }
            if (first == null) {
                open.add(new Object[] { r, bitmap, src, dst });
            } else {
                if (pairs == null) pairs = new IdentityHashMap<>();
                pairs.put(first, PAIR_FIRST);
                pairs.put(r, first);
            }
        }
        invertPairs = pairs;
        maskPairs = masks;
    }

    /** The same rectangle, to within a unit or a hundredth of its size (a driver's rounding), and the same way round */
    private static boolean samePlace(Rectangle2D a, Rectangle2D b) {
        if (a == null || b == null || a.getWidth() * b.getWidth() <= 0 || a.getHeight() * b.getHeight() <= 0) return false;
        double tol = Math.max(1, 0.01 * Math.max(Math.abs(a.getWidth()), Math.abs(a.getHeight())));
        return Math.abs(a.getX() - b.getX()) <= tol && Math.abs(a.getY() - b.getY()) <= tol
            && Math.abs(a.getWidth() - b.getWidth()) <= tol && Math.abs(a.getHeight() - b.getHeight()) <= tol;
    }

    /**
     * docx4j: the record about to be played (see {@link #pairInvertedBitmaps(Iterable)})
     * @since 17.3.8
     */
    public void setCurrentRecord(Object record) {
        currentRecord = record;
    }

    /**
     * docx4j: draws what a pair left undrawn where its second SRCINVERT was never played (a record between that
     * failed, say): the black that was kept for it.  A picture calls this after its last record.
     * @since 17.3.8
     */
    public void flushInvertedBitmaps() {
        flushHeldMask();
        if (pendingInverts.isEmpty()) return;
        AffineTransform at = graphicsCtx.getTransform();
        graphicsCtx.setTransform(new AffineTransform());
        for (PendingInvert p : pendingInverts) {
            for (MaskShape m : p.shapes) {
                if (--m.pending == 0) fillOutside(m, null);
            }
        }
        pendingInverts.clear();
        graphicsCtx.setTransform(at);
    }

    /**
     * Black outside every bitmap it was drawn for stays black: filled once the last of them is drawn.
     * @param inverse device space to the graphic context's user space, or null where they are the same
     */
    private void fillOutside(MaskShape m, AffineTransform inverse) {
        Rectangle2D bounds = m.shape.getBounds2D();
        for (Shape b : m.bitmaps) {
            Rectangle2D r = b.getBounds2D();
            double grow = Math.min(0.01, Math.min(r.getWidth(), r.getHeight()) / 4);
            if (b instanceof Rectangle2D
                    && new Rectangle2D.Double(r.getX() - grow, r.getY() - grow, r.getWidth() + 2*grow, r.getHeight() + 2*grow).contains(bounds)) {
                return;
            }
        }
        Area outside = new Area(m.shape);
        for (Shape b : m.bitmaps) outside.subtract(new Area(b));
        if (outside.isEmpty()) return;
        Paint oldPaint = graphicsCtx.getPaint();
        graphicsCtx.setPaint(Color.BLACK);
        graphicsCtx.fill(inverse == null ? outside : inverse.createTransformedShape(outside));
        graphicsCtx.setPaint(oldPaint);
    }

    private PendingInvert takePending(Object first) {
        for (int i = 0; i < pendingInverts.size(); i++) {
            if (pendingInverts.get(i).first == first) return pendingInverts.remove(i);
        }
        return null;
    }

    private Rectangle2D deviceBounds(Rectangle2D userBounds) {
        return graphicsCtx.getTransform().createTransformedShape(normalizeRect(userBounds)).getBounds2D();
    }

    /**
     * docx4j: a shape being filled, while a bitmap is between its two SRCINVERTs: where the brush is solid black, the
     * shape is kept as part of each such bitmap's mask and true is returned (the caller does not fill it).
     */
    protected boolean maskInvertedBitmaps(Shape shape) {
        if (pendingInverts.isEmpty() || shape == null) return false;
        HwmfDrawProperties prop = getProperties();
        if (prop.getBrushStyle() != HwmfBrushStyle.BS_SOLID || !isBlack(prop.getBrushColor().getColor())) return false;
        addInvertMask(shape);
        return true;
    }

    private static boolean isBlack(Color c) {
        return c != null && c.getAlpha() == 255 && (c.getRGB() & 0xFFFFFF) == 0;
    }

    private void addInvertMask(Shape userShape) {
        AffineTransform at = graphicsCtx.getTransform();
        Shape dev = at.createTransformedShape(userShape);
        Shape clip = graphicsCtx.getClip();
        if (clip != null) {
            Shape devClip = at.createTransformedShape(clip);
            if (!devClip.contains(dev.getBounds2D())) {
                Area a = new Area(dev);
                a.intersect(new Area(devClip));
                dev = a;
            }
        }
        int segments = 0;
        for (PathIterator pi = dev.getPathIterator(null); !pi.isDone(); pi.next()) segments++;
        MaskShape m = new MaskShape(dev);
        for (PendingInvert p : pendingInverts) {
            p.shapes.add(m);
            p.segments += segments;
            m.pending++;
        }
    }

    /**
     * docx4j: a raster operation other than SRCINVERT, while a bitmap is between its two SRCINVERTs: true where it
     * draws black for such a bitmap's mask, which is then kept and not drawn.
     */
    private boolean maskInvertedBitmaps(HwmfTernaryRasterOp rop, ImageRenderer img, Rectangle2D srcBounds, Rectangle2D dstBounds) {
        switch (rop) {
            case BLACKNESS:
                addInvertMask(normalizeRect(dstBounds));
                return true;
            case DPA: {
                // the brush ANDed in: black where the brush is.  A patterned brush (Office's own masks are 8 by 8)
                // is taken as black all over unless it is white all over.
                if (img != null) return false;
                HwmfDrawProperties prop = getProperties();
                HwmfBrushStyle bs = prop.getBrushStyle();
                boolean black;
                if (bs == HwmfBrushStyle.BS_SOLID) {
                    black = isBlack(prop.getBrushColor().getColor());
                } else if (bs == HwmfBrushStyle.BS_PATTERN || bs == HwmfBrushStyle.BS_DIBPATTERN || bs == HwmfBrushStyle.BS_DIBPATTERNPT) {
                    ImageRenderer bb = prop.getBrushBitmap();
                    BufferedImage bi = (bb == null) ? null : bb.getImage();
                    black = (bi != null) && !allWhite(bi);
                } else {
                    black = false;
                }
                if (!black) return false;
                addInvertMask(normalizeRect(dstBounds));
                return true;
            }
            case SRCAND: {
                // a mask bitmap over the bitmap's own place: black where the bitmap is to show
                if (img == null) return false;
                Rectangle2D dev = deviceBounds(dstBounds);
                boolean masks = false;
                for (PendingInvert p : pendingInverts) {
                    if (p.mask == null && sameBounds(p.dst, dev)) {
                        // the mask's own black and white: the image handed over has a 1-bit bitmap in the pen's
                        // and the background's colours (black and black, until the metafile sets them)
                        BufferedImage bi = ownImage(img);
                        if (bi == null) return false;
                        p.mask = bi;
                        p.maskSrc = (Rectangle2D)srcBounds.clone();
                        masks = true;
                    }
                }
                return masks;
            }
            default:
                return false;
        }
    }

    private static boolean sameBounds(Rectangle2D a, Rectangle2D b) {
        double tol = 1e-6 * Math.max(1, Math.max(a.getWidth(), a.getHeight()));
        return Math.abs(a.getMinX() - b.getMinX()) <= tol && Math.abs(a.getMinY() - b.getMinY()) <= tol
            && Math.abs(a.getMaxX() - b.getMaxX()) <= tol && Math.abs(a.getMaxY() - b.getMaxY()) <= tol;
    }

    /** docx4j: a pair's second SRCINVERT: the bitmap, where black was drawn since its first */
    private void drawInvertedPair(PendingInvert p, ImageRenderer img, Rectangle2D srcBounds, Rectangle2D dstBounds) {
        if (p.mask != null) {
            BufferedImage bi = img.getImage();
            if (bi != null) {
                drawBitmap(new BufferedImageRenderer(maskedBy(bi, srcBounds, p.mask, p.maskSrc)), srcBounds, dstBounds, null, null);
            }
        }
        if (p.shapes.isEmpty()) {
            // nothing black in between: the two cancel
            return;
        }

        final AffineTransform at = graphicsCtx.getTransform();
        final AffineTransform inverse;
        try {
            inverse = at.createInverse();
        } catch (NoninvertibleTransformException e) {
            return;
        }
        Shape dstDevice = at.createTransformedShape(normalizeRect(dstBounds));
        Rectangle2D dst = dstDevice.getBounds2D();
        if ((at.getType() & ~(AffineTransform.TYPE_MASK_SCALE | AffineTransform.TYPE_TRANSLATION | AffineTransform.TYPE_FLIP | AffineTransform.TYPE_QUADRANT_ROTATION)) == 0) {
            dstDevice = dst;
        }
        // just inside the bitmap's edges: a shape that only touches the bitmap does not show it, and one that
        // reaches its edges covers it
        double inset = Math.min(0.01, Math.min(dst.getWidth(), dst.getHeight()) / 4);
        Rectangle2D inner = new Rectangle2D.Double(dst.getX() + inset, dst.getY() + inset, dst.getWidth() - 2*inset, dst.getHeight() - 2*inset);

        List<Shape> masks = new ArrayList<>();
        for (MaskShape m : p.shapes) masks.add(m.shape);
        if (masks.size() > 1 && p.segments <= MASK_UNION_SEGMENTS) {
            Area union = new Area();
            for (Shape s : masks) union.add(s instanceof Area ? (Area)s : new Area(s));
            masks = java.util.Collections.<Shape>singletonList(union);
        }

        boolean drawn = false;
        for (Shape s : masks) {
            if (s.intersects(inner) && s.contains(inner)) {
                // the whole bitmap: no clip needed, and nothing more to draw
                drawBitmap(img, srcBounds, dstBounds, null, null);
                drawn = true;
                break;
            }
        }
        if (!drawn) {
            for (Shape s : masks) {
                if (!s.intersects(inner)) continue;
                drawBitmap(img, srcBounds, dstBounds, inverse.createTransformedShape(s), null);
            }
        }

        for (MaskShape m : p.shapes) {
            m.bitmaps.add(dstDevice);
            if (--m.pending == 0) fillOutside(m, inverse);
        }
    }

    /** docx4j: the image with its black pixels transparent */
    static BufferedImage withoutBlack(BufferedImage img) {
        final int w = img.getWidth(), h = img.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            img.getRGB(0, y, w, 1, row, 0, w);
            for (int x = 0; x < w; x++) {
                if ((row[x] & 0xFFFFFF) == 0) row[x] = 0;
            }
            out.setRGB(0, y, w, 1, row, 0, w);
        }
        return out;
    }

    private static boolean allBlack(BufferedImage img) {
        final int w = img.getWidth(), h = img.getHeight();
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            img.getRGB(0, y, w, 1, row, 0, w);
            for (int x = 0; x < w; x++) {
                if ((row[x] >>> 24) != 0 && (row[x] & 0xFFFFFF) != 0) return false;
            }
        }
        return true;
    }

    private static boolean allWhite(BufferedImage img) {
        final int w = img.getWidth(), h = img.getHeight();
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            img.getRGB(0, y, w, 1, row, 0, w);
            for (int x = 0; x < w; x++) {
                if (!isWhite(row[x])) return false;
            }
        }
        return true;
    }

    /** white, or nothing at all: what SRCAND leaves alone */
    private static boolean isWhite(int argb) {
        return (argb >>> 24) == 0 || (argb & 0xFFFFFF) == 0xFFFFFF;
    }

    /**
     * docx4j: the bitmap, transparent where the mask is white (or transparent): what SRCINVERT, SRCAND of the mask and
     * SRCINVERT again leave of it.  The mask's part (maskSrc) lies over the bitmap's part (src).
     */
    static BufferedImage maskedBy(BufferedImage bitmap, Rectangle2D src, BufferedImage mask, Rectangle2D maskSrc) {
        final int w = bitmap.getWidth(), h = bitmap.getHeight();
        final int mw = mask.getWidth(), mh = mask.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] row = new int[w];
        int[] maskRow = new int[mw];
        int[] mxOf = new int[w];
        for (int x = 0; x < w; x++) {
            mxOf[x] = (int)Math.floor(maskSrc.getX() + (x + 0.5 - src.getX()) / src.getWidth() * maskSrc.getWidth());
        }
        for (int y = 0; y < h; y++) {
            int my = (int)Math.floor(maskSrc.getY() + (y + 0.5 - src.getY()) / src.getHeight() * maskSrc.getHeight());
            if (my < 0 || my >= mh) {
                // no mask here: nothing drawn (the row is transparent)
                continue;
            }
            bitmap.getRGB(0, y, w, 1, row, 0, w);
            mask.getRGB(0, my, mw, 1, maskRow, 0, mw);
            for (int x = 0; x < w; x++) {
                int mx = mxOf[x];
                row[x] = (mx < 0 || mx >= mw || isWhite(maskRow[mx])) ? 0 : (row[x] | 0xFF000000);
            }
            out.setRGB(0, y, w, 1, row, 0, w);
        }
        return out;
    }

    private static Rectangle2D normalizeRect(Rectangle2D dstBounds) {
        return new Rectangle2D.Double(
            dstBounds.getWidth() >= 0 ? dstBounds.getMinX() : dstBounds.getMaxX(),
            dstBounds.getHeight() >= 0 ? dstBounds.getMinY() : dstBounds.getMaxY(),
            Math.abs(dstBounds.getWidth()),
            Math.abs(dstBounds.getHeight()));
    }

    private static Insets getSubImageInsets(Rectangle2D srcBounds, Rectangle2D nativeBounds) {
        // Todo: check if we need to normalize srcBounds x/y, in case of flipped images
        // for now we assume the width/height is positive
        int left = (int)Math.round((srcBounds.getX()-nativeBounds.getX())/nativeBounds.getWidth()*100_000.);
        int top = (int)Math.round((srcBounds.getY()-nativeBounds.getY())/nativeBounds.getHeight()*100_000.);
        int right = (int)Math.round((nativeBounds.getMaxX()-srcBounds.getMaxX())/nativeBounds.getWidth()*100_000.);
        int bottom = (int)Math.round((nativeBounds.getMaxY()-srcBounds.getMaxY())/nativeBounds.getHeight()*100_000.);

        return new Insets(top, left, bottom, right);
    }

    /**
     * @return the initial AffineTransform, when this graphics context was created
     */
    public AffineTransform getInitTransform() {
        return new AffineTransform(initialAT);
    }

    /**
     * @return the current AffineTransform
     */
    public AffineTransform getTransform() {
        return new AffineTransform(graphicsCtx.getTransform());
    }

    /**
     * Set the current AffineTransform
     * @param tx the current AffineTransform
     */
    public void setTransform(AffineTransform tx) {
        graphicsCtx.setTransform(tx);
    }

    /**
     * Set the new clipping region
     *
     * @param clip the next clipping region to be processed
     * @param regionMode the mode and operation of how to apply the next clipping region
     * @param useInitialAT if true, the clipping is applied on the initial (world) coordinate system
     */
    public void setClip(Shape clip, HwmfRegionMode regionMode, boolean useInitialAT) {
        final AffineTransform at = graphicsCtx.getTransform();
        if (useInitialAT) {
            graphicsCtx.setTransform(getInitTransform());
        }

        final Shape oldClip = graphicsCtx.getClip();
        final Shape newClip = regionMode.applyOp(oldClip, clip);
        if (!Objects.equals(oldClip, newClip)) {
            graphicsCtx.setClip(newClip);
        }

        if (useInitialAT) {
            graphicsCtx.setTransform(at);
        }
        prop.setClip(graphicsCtx.getClip());
    }

    public ImageRenderer getImageRenderer(String contentType) {
        // TODO: refactor DrawPictureShape method to POI Common
        // docx4j: was DrawPictureShape.getImageRenderer(..); see ImageRendererFactory
        return ImageRendererFactory.getImageRenderer(graphicsCtx, contentType);
    }


    @Internal
    static class BufferedImageRenderer extends BitmapImageRenderer {
        public BufferedImageRenderer(BufferedImage img) {
            this.img = img;
        }
    }
}
