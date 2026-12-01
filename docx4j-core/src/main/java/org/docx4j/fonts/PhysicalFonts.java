package org.docx4j.fonts;

import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.AccessController;
import java.security.PrivilegedAction;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.docx4j.Docx4jProperties;
import org.docx4j.fonts.fop.apps.FOPException;
import org.docx4j.fonts.fop.apps.io.InternalResourceResolver;
import org.docx4j.fonts.fop.apps.io.ResourceResolverFactory;
import org.docx4j.fonts.fop.fonts.EmbedFontInfo;
import org.docx4j.fonts.fop.fonts.FontCache;
import org.docx4j.fonts.fop.fonts.FontEventAdapter;
import org.docx4j.fonts.fop.fonts.FontTriplet;
import org.docx4j.fonts.fop.fonts.autodetect.FontFileFinder;
import org.docx4j.fonts.fop.fonts.autodetect.FontInfoFinder;
import org.docx4j.fonts.microsoft.MicrosoftFonts;
import org.docx4j.fonts.microsoft.MicrosoftFontsRegistry;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.org.apache.fop.events.DefaultEventBroadcaster;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

//import com.lowagie.text.pdf.BaseFont;

/**
 * The fonts which are physically installed on the system.
 * 
 * They can be discovered automatically, or you can
 * just add specific fonts.
 * 
 * Since 11.5.8 you can discover fonts in jars on your classpath
 * using method discoverJarFonts
 * 
 * Do NOT add fonts embedded in a docx to physicalFontMap!
 * 
 * @author jharrop
 *
 */
public class PhysicalFonts {

	protected static Logger log = LoggerFactory.getLogger(PhysicalFonts.class);
	
	protected static FontCache fontCache;

	
	/** These are the physical fonts on the system which we have discovered. 
	 * Do NOT add fonts embedded in a docx to physicalFontMap! */ 
	private final static Map<String, PhysicalFont> physicalFontMap;
	
	/** @deprecated the live map, keyed by the lower-cased name; use {@link #get}, which
	 *  is case-insensitive.  Fonts embedded in a document are never in it. */
	@Deprecated
	public static Map<String, PhysicalFont> getPhysicalFonts() {
		return physicalFontMap;
	}
	
	/**
	 * Get a PhysicalFont 
	 * by case-insensitive name.  (Although Word always
	 * uses Title Case for font names, it is actually
	 * case insensitive; the spec is silent on this.)  
	 * 
	 * @param key the font's name, with or without the suffix of a twin
	 *        (see {@link #stripSuffixes}); null is tolerated
	 * @return the font, or null where this machine has none of that name
	 */
	public static PhysicalFont get(String key) {
		if (key==null) return null;
		return physicalFontMap.get(stripSuffixes(key).toLowerCase());
	}

	/**
	 * The physical font name without the suffixes the FO layer adds: a font-family may
	 * carry one or more of the suffixes for a twin FopConfigUtil declares from the same
	 * file - the kerned twin (per-run kerning), the twin with no OpenType features
	 * (per-run ligatures, 17.0.5), the alias for a document font with no bold face
	 * (17.2.0) - and they stack ("+nobold+noliga"), so every one of them is stripped.
	 *
	 * @since 17.2.0 (the stripping itself since 17.0.5; here so that the Mapper's
	 *        lookup by physical name strips the same way)
	 */
	public static String stripSuffixes(String key) {
		if (key==null) return null;
		boolean stripped = true;
		while (stripped) {
			stripped = false;
			for (String suffix : new String[] { RunFontSelector.KERNED_SUFFIX, RunFontSelector.NOLIGA_SUFFIX,
					PhysicalFont.NOBOLD_SUFFIX, PhysicalFont.NOITALIC_SUFFIX }) {
				if (key.endsWith(suffix)) {
					key = key.substring(0, key.length() - suffix.length());
					stripped = true;
				}
			}
		}
		return key;
	}
	/**
	 * Put a PhysicalFont 
	 * by case-insensitive name.  (Although Word always
	 * uses Title Case for font names, it is actually
	 * case insensitive; the spec is silent on this.)  
	 * 
	 * @param key the name to register the font under
	 * @param pf the font.  Never one embedded in a docx: those are document specific
	 */
	public static void put(String key, PhysicalFont pf) {
		if (physicalFontMap.get(key.toLowerCase())!=null) {
			log.warn("Overwriting existing physicalFontMap entry: " + key.toLowerCase());
		}
		physicalFontMap.put(key.toLowerCase(), pf);
	}

	private final static Map<String, PhysicalFont> physicalFontMapByFilenameLowercase;

    private static InternalResourceResolver fontResolver;        
	
    // parse font to ascertain font info
    private static FontInfoFinder fontInfoFinder; 

    private static String osName;
    
    static {
		
		try {

		    osName = System.getProperty("os.name");

	        fontCache = FontCache.load();
	        if (fontCache == null) {
	            fontCache = new FontCache();
	        }			
			
			physicalFontMap = new HashMap<String, PhysicalFont>();
			physicalFontMapByFilenameLowercase 
							= new HashMap<String, PhysicalFont>();

			URI baseUri = new URI("/");  
			fontResolver = new InternalResourceResolver(baseUri,
					ResourceResolverFactory.createDefaultResourceResolver()) ;
			
            // parse font to ascertain font info
			fontInfoFinder = new FontInfoFinder();			
			
		} catch (Exception exc) {
			throw new RuntimeException(exc);
		}
	}

    
	/** The resolver this class reads font files with, for {@link MetricsOnlyFonts}, which
	 *  loads faces for their metrics without registering them here.  @since 17.2.0 */
	static InternalResourceResolver fontResolver() {
		return fontResolver;
	}

    private static String regex;
	public static String getRegex() {
		return regex;
	}
	
	/**
	 *  Set a regex to limit to the common fonts in order to lower memory use.
	 *  eg on Mac regex=".*(Courier New|Arial|Times New Roman|Comic Sans|Georgia|Impact|Lucida Console|Lucida Sans Unicode|Palatino Linotype|Tahoma|Trebuchet|Verdana|Symbol|Webdings|Wingdings|MS Sans Serif|MS Serif).*";
	 *  on Windows:  regex=".*(calibri|cour|arial|times|comic|georgia|impact|LSANS|pala|tahoma|trebuc|verdana|symbol|webdings|wingding).*";
	 *  
	 *  If you want to use this, set it before instantiating a Mapper. 
	 *  
	 *  @since 2.8.1
	 */
	public static void setRegex(String regex) {
		PhysicalFonts.regex = regex;
	}
    
	
	/**
	 * Autodetect fonts available on the system.
	 * 
	 */ 
	public final static void discoverPhysicalFonts() throws Exception {
		
		// Currently we use FOP - inspired by org.apache.fop.render.PrintRendererConfigurator
		// iText also has a font discoverer (which we could use
		// instead, but don't, since in docx4j we're settled on
		// PDF output via XSL FO)		
		
		
		FontEventAdapter fea = new FontEventAdapter(new DefaultEventBroadcaster());
        FontFileFinder fontFileFinder = new FontFileFinder(fea);
        
        // Automagically finds a list of font files on local system
        // based on os.name
        List fontFileList = fontFileFinder.find();      
        
        
        if (regex==null) {
            for (Iterator iter = fontFileList.iterator(); iter.hasNext();) {

            	Object fontFile = iter.next();
            	try {
                	URI fontUrl = getURI(fontFile);

                    // parse font to ascertain font info
                	addPhysicalFont( fontUrl);
            	} catch (Throwable t) {
            		logDiscoveryFailure(fontFile, t);
            	}
            }
        } else {
        	Pattern pattern = Pattern.compile(regex);
            for (Iterator iter = fontFileList.iterator(); iter.hasNext();) {

            	Object fontFile = iter.next();
            	try {
                	URI fontUrl = getURI(fontFile);


                    // parse font to ascertain font info
                	if (pattern.matcher(fontUrl.toString()).matches()){
                		addPhysicalFont( fontUrl);
                	} else {
                		// the regex excludes this font file
                	}
            	} catch (Throwable t) {
            		logDiscoveryFailure(fontFile, t);
            	}
            }
        }
        
        // NB fonts embedded in a docx are deliberately not discovered here: they are
        // document specific (docx4j 3.2.2), and live on the document's Mapper instead.
                
	}
	
	/**
	 * Report a font file which couldn't be processed, so the user can tell which one it was,
	 * without aborting discovery of the remaining fonts.
	 *
	 * Rethrows an error which says the JVM itself is in trouble - an OutOfMemoryError, or a
	 * LinkageError - since skipping a font is no answer to that.
	 *
	 * @since 17.0.2
	 */
	private static void logDiscoveryFailure(Object fontFile, Throwable t) {

		if (t instanceof VirtualMachineError) {
			throw (VirtualMachineError)t;
		}
		if (t instanceof LinkageError) {
			throw (LinkageError)t;
		}

		log.warn("Ignoring " + fontFile + "; caused " + t.getClass().getName()
				+ (t.getMessage()==null ? "" : ": " + t.getMessage()) );
		if (log.isDebugEnabled()) {
			log.debug(String.valueOf(fontFile) + " caused ", t);
		}
	}

	private static URI getURI(Object o) throws Exception {
		
    	if (o instanceof java.io.File) {
    		// Running in Tomcat
    		java.io.File f = (java.io.File)o;
    		return f.toURL().toURI();
    	} else if (o instanceof java.net.URL) {
    		return ((URL)o).toURI();
    	} else {
    		throw new Exception("Unexpected object:" + o.getClass().getName() );
    	}        	
	}

	private static boolean loggedWarningAlready = false;
	
	/**
	 * Add a physical font's EmbedFontInfo object.  Not to be used for embedded fonts.
	 *
	 * @param fontUrl eg new java.net.URL("file:" + path)
	 */
	public static void addPhysicalFont(URI fontUrl) {
		addPhysicalFonts(null, fontUrl);
	}

	/**
	 * Add a physical font's EmbedFontInfo object.  Not to be used for embedded fonts.
	 * 
	 * @param fontUrl eg new java.net.URL("file:" + path)
	 */
	public static void addPhysicalFonts(String nameAsInFontTablePart, URI fontUrl) {

		List<PhysicalFont> physicalFonts = getPhysicalFont( nameAsInFontTablePart,  fontUrl);
		if (physicalFonts==null) return;
		putPhysicalFonts(nameAsInFontTablePart, physicalFonts);
		
	}

	/**
	 * Register these fonts, which one font file yielded.
	 *
	 * @param nameAsInFontTablePart the document font name this file was fetched for, or
	 *        null when discovering the machine's fonts
	 * @param physicalFonts the faces the file yielded
	 * @since 11.5.8
	 */
	public static void putPhysicalFonts(String nameAsInFontTablePart, List<PhysicalFont> physicalFonts) {
		
		for (PhysicalFont pf : physicalFonts) {
			
	        if (pf!=null) {
	        		        	
	        	/* Add it to the map, unless a plainer face is registered under that name
	        	 * already.  A whole family can report one name: in the URW base 35 (the
	        	 * ghostscript fonts most Linux boxes have), URW Gothic Book, Demi, Book
	        	 * Oblique and Demi Oblique all call themselves "URW Gothic", and FOP
	        	 * reports each as weight 400 upright, so the four are indistinguishable
	        	 * here except by file name.  Registering them last-one-wins made the name
	        	 * mean whichever the file system happened to hand over last - on this
	        	 * developer's box "Nimbus Roman" was NimbusRoman-BoldItalic and "URW
	        	 * Gothic" was URWGothic-DemiOblique - so a substitution which asked for
	        	 * the family got a bold italic.  Only when discovering fonts: a caller
	        	 * naming a font file for a document font still gets what it asked for.
	        	 * @since 17.0.5
	        	 */
	        	PhysicalFont incumbent = nameAsInFontTablePart==null ? get(pf.getName()) : null;
	        	if (incumbent==null || styleRank(pf) < styleRank(incumbent)) {
	        		put(pf.getName(), pf);
	        		log.debug("Added '" + pf.getName() + "' -> " + pf.getEmbeddedURI());
	        	} else {
	        		log.debug("Keeping '" + pf.getName() + "' -> " + incumbent.getEmbeddedURI()
	        				+ "; plainer than " + pf.getEmbeddedURI());
	        	}

				if (nameAsInFontTablePart != null 
						&& get(nameAsInFontTablePart)==null) {
					
					put(nameAsInFontTablePart, pf);
					log.debug("Added '" + nameAsInFontTablePart + "' -> " + pf.getEmbeddedURI());
				}
	    		
	    		// We also need to add it to map by filename
	    		String filename = pf.getEmbeddedURI().toString();
	    		// eg on Windows:  file:/C:/Windows/FONTS/cour.ttf
	    				    		
	    		filename = filename.substring( filename.lastIndexOf("/")+1).toLowerCase();
	    		
	    		if (osName.startsWith("Mac")) {
	    			filename = filename.replace("%20", " "); 
	    			/* there are a few like this on Windows as well, but they're exotic, 
	    			 * eg  biondi%20light.ttf catriel ligurino *Tiger* tandelle
	    			 */
	    		}
	    		physicalFontMapByFilenameLowercase.put(filename, pf);
	    		log.debug("added to filename map: " + filename);
	        	
	        }			
		}
	}
	
	/**
	 * Get a physical font's EmbedFontInfo object.
	 * 
	 * @param fontUrl eg new java.net.URL("file:" + path)
	 */
	public static List<PhysicalFont> getPhysicalFont(String nameAsInFontTablePart, URI fontUrl) {

		return getPhysicalFont(nameAsInFontTablePart, fontUrl, fontResolver);
	}
	
	
	/**
	 * Get a physical font's EmbedFontInfo object.
	 * 
	 * @param fontUrl eg new java.net.URL("file:" + path)
	 * 
	 * @since 11.5.8
	 */
	public static List<PhysicalFont> getPhysicalFont(String nameAsInFontTablePart, URI fontUrl, InternalResourceResolver fontResolver) {

		List<PhysicalFont> pfList = new ArrayList<PhysicalFont>();
		
		if (log.isDebugEnabled() ) {
			log.debug("nameAsInFontTablePart: " + nameAsInFontTablePart);
		}
		
		EmbedFontInfo[] embedFontInfoList = fontInfoFinder.find(fontUrl, fontResolver, fontCache);
		
		if (embedFontInfoList==null) {
			// FontInfoFinder has already logged this font, with the reason, at WARN;
			// no point repeating it here.
			log.debug("Aborting: " + fontUrl.toString() );
			return null;
		}
		
		StringBuffer debug = new StringBuffer();
		for ( EmbedFontInfo fontInfo : embedFontInfoList ) {
			
			/* EmbedFontInfo has:
			 * - subFontName (if the underlying CustomFont is a TTC)
			 * - PostScriptName = CustomFont.getFontName()
			 * - FontTriplets named:
			 * 		- CustomFont.getFullName() with quotes stripped
			 * 		- CustomFont.getFontName() with whitespace stripped
			 * 		- each family name        (with quotes stripped)
			 * 
			 * By creating one PhysicalFont object 
			 * per triplet, each referring to the same
			 * EmbedFontInfo, we increase the chances 
			 * of a match
			 * 
				ComicSansMS
				.. triplet Comic Sans MS (priority + 0
				.. triplet ComicSansMS (priority + 0
				
				ComicSansMS-Bold
				.. triplet Comic Sans MS Bold (priority + 0
				.. triplet ComicSansMS-Bold (priority + 0
				.. triplet Comic Sans MS (priority + 5
			 * 
			 * but the second triplet is what FOP creates where its
			 * getPostScriptName() 
			 * does FontUtil.stripWhiteSpace(getFullName());.
			 * 
			 * and the third is just the family name.
			 * 
			 * So we only get the first.
			 * 
			 */
			
			
			if (fontInfo == null) {
				continue;
			}
			
			debug.append("------- \n");
			
			 try {
				debug.append(fontInfo.getPostScriptName() + "\n" );
				if (!fontInfo.isEmbeddable() ) {			        	
					 
						/*
						 * No point looking at this font, since if we tried to use it,
						 * later, we'd get:
						 *  
						 * com.lowagie.text.DocumentException: file:/usr/share/fonts/truetype/ttf-tamil-fonts/lohit_ta.ttf cannot be embedded due to licensing restrictions.
							at com.lowagie.text.pdf.TrueTypeFont.<init>(TrueTypeFont.java:364)
							at com.lowagie.text.pdf.TrueTypeFont.<init>(TrueTypeFont.java:335)
							at com.lowagie.text.pdf.BaseFont.createFont(BaseFont.java:399)
							at com.lowagie.text.pdf.BaseFont.createFont(BaseFont.java:345)
							at org.xhtmlrenderer.pdf.ITextFontResolver.addFont(ITextFontResolver.java:164)
							
							will be thrown if os_2.fsType == 2
							
						 */
				    	log.warn(fontInfo.getEmbedURI() + " is not embeddable; ignoring this font.");
					 
				    continue;
				 }
			} catch (Exception e1) {
				// NB isEmbeddable() only exists in our patched FOP
				if (!loggedWarningAlready) {
					log.warn("Not using patched FOP; isEmbeddable() method missing.");
					loggedWarningAlready = true;
				}				
			}
				
			PhysicalFont pf; 
			
				FontTriplet triplet = (FontTriplet)fontInfo.getFontTriplets().get(0); 
				// The first triplet only, ie the full name (see the note above): the
				// family-name triplets are not registered, so a document which asks for a
				// typographic family name alone does not find the face by it.
		    	
		        String lower = fontInfo.getEmbedURI().toString().toLowerCase();
		        log.debug("Processing physical font: " + lower);
				debug.append(".. triplet " + triplet.getName() 
						+ " (priority " + triplet.getPriority() +"\n" );
		        		        
		        pf = null;
		        // xhtmlrenderer's org.xhtmlrenderer.pdf.ITextFontResolver.addFont
		        // can handle
		        // .otf, .ttf, .ttc, .pfb
		        if (lower.endsWith(".otf") || lower.endsWith(".ttf") || lower.endsWith(".ttc") ) {
		        	pf = new PhysicalFont(triplet.getName(), fontInfo, fontResolver);
		        } else if (lower.endsWith(".pfb") ) {
		        	// See whether we have everything org.xhtmlrenderer.pdf.ITextFontResolver.addFont
		        	// will need - for a .pfb file, it needs a corresponding .afm or .pfm
					String afm = FontUtils.pathFromURL(lower);
					afm = afm.substring(0, afm.length()-4 ) + ".afm";  // drop the 'file:'
					log.debug("Looking for: " + afm);					
					File f = new File(afm);
			        if (f.exists()) {
			        	
			        	log.debug(".. found");

// Uncomment if you want to use the iText stuff in docx4j-extras			        	
//			        	// We're only interested if this font supports UTF-8 encoding
//			        	// since otherwise iText can't use it (at least on a
//			        	// UTF8 encoded XHTML document) 
//			        	try {
//			    		    BaseFont bf = BaseFont.createFont(afm,
//			    		    		BaseFont.IDENTITY_H, 
//									BaseFont.NOT_EMBEDDED);
//						} catch (java.io.UnsupportedEncodingException uee) {
//							log.error(afm + " does not support UTF encoding, so ignoring");
//							continue;
//						} catch (Exception e) {
//							log.error(e.getMessage(), e);
//							continue;
//						}
			        	pf = new PhysicalFont(triplet.getName(),fontInfo, fontResolver);
			        	
			        	
			        } else {
			        	// Should we be doing afm first, or pfm?
						String pfm = FontUtils.pathFromURL(lower);
						pfm = pfm.substring(0, pfm.length()-4 ) + ".pfm";  // drop the 'file:'
						log.debug("Looking for: " + pfm);
						f = new File(pfm);
				        if (f.exists()) {				
				        	log.debug(".. found");

				        	// Uncomment if you want to use the iText stuff in docx4j-extras			        					        	
//				        	// We're only interested if this font supports UTF-8 encoding
//				        	try {
//				    		    BaseFont bf = BaseFont.createFont(pfm,
//				    		    		BaseFont.IDENTITY_H, 
//										BaseFont.NOT_EMBEDDED);
//							} catch (java.io.UnsupportedEncodingException uee) {
//								log.error(pfm + " does not support UTF encoding, so ignoring");
//								continue;
//							} catch (Exception e) {
//								log.error(e.getMessage(), e);
//								continue;
//							}
				        	pf = new PhysicalFont(triplet.getName(), fontInfo, fontResolver);
				        } else {
				    		log.warn("Skipping " + triplet.getName() + "; couldn't find .afm or .pfm for : " 
				    					+ fontInfo.getEmbedURI());                	                    					        	
				        }
			        }
		        } else {                    	
		    		log.warn("Skipping " + triplet.getName() + "; unsupported type: " + fontInfo.getEmbedURI());                	                    	
		        }
		        
		        if (pf!=null) {
					pfList.add(pf);
		        }

			}            	
		
		log.debug(debug.toString() );
		return pfList;
	}
	
	/**
	 * How far this font is from the plain upright face of its family, judged from its
	 * file name (the style is not in the family name of the fonts this is for, and FOP's
	 * font detection reports them all as upright weight 400).  Lower is plainer.
	 *
	 * @since 17.0.5
	 */
	private static int styleRank(PhysicalFont pf) {

		java.net.URI uri = pf==null ? null : pf.getEmbeddedURI();
		String name = uri==null ? null : uri.toString();
		if (name==null) return 0;
		name = name.substring(name.lastIndexOf('/')+1).toLowerCase();
		int dot = name.lastIndexOf('.');
		if (dot>0) name = name.substring(0, dot);
		// the style is what follows the family in a PostScript file name
		// (NimbusRoman-BoldItalic, C059-BdIta, URWGothic-BookOblique)
		int dash = name.lastIndexOf('-');
		String style = dash>0 ? name.substring(dash+1) : name;
		if (style.contains("ita") || style.contains("obli")) return 8;
		for (String bolder : new String[] { "bold", "bd", "black", "blk", "heavy",
				"demi", "semi", "ultra" }) {
			if (style.contains(bolder)) return 4;
		}
		if (style.contains("light") || style.contains("thin")) return 2;
		return 0;
	}

	/**
	 * The bold, italic or bold-italic face of a family MicrosoftFontsRegistry knows
	 * nothing about - which is every substitute {@code Mapper} reaches outside that
	 * table (DejaVu Sans, Noto Sans, P052, Carlito, Caladea, the URW base 35 ...).
	 *
	 * <p>Without this, a document font mapped to such a family was declared to FOP as
	 * the regular file with {@code simulate-style="true"}, so FOP synthesised its bold
	 * by re-stroking the regular glyphs: the ink looked bold but every advance width was
	 * the regular face's.  Measured against Word's own PDFs, bold headings came out
	 * 11-18% narrow ("Partita IVA" 42.2pt against Word's 49.6, "Dato da sincronizzare"
	 * 86.9 against 97.1), and a centred Verdana title 240.0pt against Word's 270.7 -
	 * while the regular weight of the same documents measured 0.9996 of Word's.</p>
	 *
	 * <p>Two routes, in order: the face's own name ("DejaVu Sans" + " Bold", "Carlito
	 * Regular" -> "Carlito" + " Bold"), and failing that the file name, since a whole
	 * URW family reports one name and is told apart only by its file (P052-Roman.otf ->
	 * P052-Bold.otf).  Both are exact lookups in the maps discovery built, so a family
	 * which really has no such face still gets none.</p>
	 *
	 * @since 17.1.0
	 */
	static PhysicalFont siblingFace(PhysicalFont pf, boolean bold, boolean italic) {

		if (pf==null || (!bold && !italic)) return null;

		String name = pf.getName();
		if (name!=null) {
			String family = name.toLowerCase();
			for (String plain : new String[] { " regular", " roman", " book", " normal", " upright" }) {
				if (family.endsWith(plain)) {
					family = family.substring(0, family.length()-plain.length());
					break;
				}
			}
			for (String style : styleWords(bold, italic)) {
				PhysicalFont candidate = physicalFontMap.get(family + " " + style);
				if (candidate!=null && candidate!=pf) return candidate;
			}
		}

		java.net.URI uri = pf.getEmbeddedURI();
		if (uri!=null) {
			String file = uri.toString();
			file = file.substring(file.lastIndexOf('/')+1);
			int dot = file.lastIndexOf('.');
			if (dot>0) {
				String ext = file.substring(dot).toLowerCase();
				String stem = file.substring(0, dot);
				int dash = stem.lastIndexOf('-');
				if (dash>0) stem = stem.substring(0, dash);
				for (String style : fileStyleWords(bold, italic)) {
					PhysicalFont candidate = physicalFontMapByFilenameLowercase.get(
							(stem + "-" + style + ext).toLowerCase());
					if (candidate!=null && candidate!=pf) return candidate;
				}
			}
		}
		return null;
	}

	private static String[] styleWords(boolean bold, boolean italic) {
		if (bold && italic) return new String[] { "bold italic", "bold oblique" };
		if (bold) return new String[] { "bold" };
		return new String[] { "italic", "oblique" };
	}

	private static String[] fileStyleWords(boolean bold, boolean italic) {
		// "Demi" is the URW base 35's bold (URWGothic-Demi.otf, and a whole URW family
		// reports one name, so the file is the only way to reach it)
		if (bold && italic) return new String[] { "BoldItalic", "BoldOblique", "BdIta", "DemiOblique" };
		if (bold) return new String[] { "Bold", "Bd", "Demi" };
		return new String[] { "Italic", "Oblique", "Ita" };
	}

	/**
	 * The face a MicrosoftFonts.xml variant entry (bold, italic, bolditalic) names, by its
	 * file: the entry's macOS filename where this is a Mac and it gives one (an installed
	 * Microsoft font's file is named differently there, "Arial Bold.ttf" for arialbd.ttf),
	 * then the entry's ordinary filename - a font from one of docx4j's font jars or a Linux
	 * package keeps its distribution filename whatever the OS - and failing both, the
	 * family's {@link #siblingFace}.
	 *
	 * <p>Until 17.3.8 a Mac returned null wherever the entry had no {@code mac} filename,
	 * and the ordinary filename was never tried: Carlito, whose entry names
	 * carlito-bold.ttf and no mac file, has exactly that file on the classpath
	 * (docx4j-export-fo-fonts-crosextra), yet a Mac answered "no bold face", so every
	 * family substituted by such a face was declared to FOP without its real bold and
	 * italic, and a chart's bold Calibri labels were drawn in Carlito's regular face
	 * (ChartBoxFoTest).</p>
	 */
	private static PhysicalFont registeredFace(String macFilename, String filename,
			PhysicalFont pf, boolean bold, boolean italic) {
		PhysicalFont face = null;
		if (osName.startsWith("Mac") && macFilename!=null) {
			face = physicalFontMapByFilenameLowercase.get(macFilename.toLowerCase());
		}
		if (face==null && filename!=null) {
			face = physicalFontMapByFilenameLowercase.get(filename.toLowerCase());
		}
		if (face==null) {
			log.debug("Registered face file not discovered for: " + pf.getName()
					+ " (" + filename + ")");
			return siblingFace(pf, bold, italic);
		}
		return face;
	}

	public static PhysicalFont getBoldForm( PhysicalFont pf) {
		if (pf.isNoBoldFace()) return null; // FOP synthesises it at the regular advances (17.2.0)
		if (pf.isNoItalicFace()) { // the regular face's bold, as getItalicForm does for +nobold (17.3.1)
			PhysicalFont regular = get(pf.getName());
			return (regular == null || regular == pf) ? null : getBoldForm(regular);
		}

		// look up the font in MicrosoftFontsRegistry
		MicrosoftFonts.Font msFont = MicrosoftFontsRegistry.getMsFonts().get(pf.getName() );

		if (msFont==null) {
			log.debug("No entry in MicrosoftFontsRegistry for: " + pf.getName());
			return siblingFace(pf, true, false);
		}

		if (msFont.getBold()==null) {
			log.debug("No bold form for: " + pf.getName());
			return siblingFace(pf, true, false);
		}
		// We have to go via the file name, grrr..
		// since MicrosoftFonts.xml doesn't give the associate font name
		return registeredFace(msFont.getBold().getMac(), msFont.getBold().getFilename(),
				pf, true, false);
	}
	
	public static PhysicalFont getBoldItalicForm( PhysicalFont pf) {
		if (pf.isNoBoldFace()) return null; // as getBoldForm (17.2.0)
		if (pf.isNoItalicFace()) return null; // as getItalicForm (17.3.1)
		
		// look up the font in MicrosoftFontsRegistry
		MicrosoftFonts.Font msFont = MicrosoftFontsRegistry.getMsFonts().get(pf.getName() );
		
		if (msFont==null) {
			log.debug("No entry in MicrosoftFontsRegistry for: " + pf.getName());
			return siblingFace(pf, true, true);
		}
		
		if (msFont.getBolditalic()==null) {
			log.debug("No Bolditalic form for: " + pf.getName());
			return siblingFace(pf, true, true);
		}
		// We have to go via the file name, grrr..
		// since MicrosoftFonts.xml doesn't give the associate font name
		return registeredFace(msFont.getBolditalic().getMac(), msFont.getBolditalic().getFilename(),
				pf, true, true);
	}
	
	public static PhysicalFont getItalicForm( PhysicalFont pf) {
		if (pf.isNoItalicFace()) return null; // FOP shears the regular face, as Word does (17.3.1)
		/* The +nobold alias (PhysicalFont.noBoldFaceAlias) stands for its family's regular
		 * face, and has that face's italic: looked up under the alias's own name it found
		 * none, and FOP drew the family's italic runs upright.  Measured on corpus document
		 * 2065, whose italic paragraphs hold runs in Calibri Light: Word draws them in Calibri
		 * Light Italic, docx4j drew them in Calibri Light, wider, and a line Word fills to the
		 * margin broke a word early.  @since 17.3.1 */
		if (pf.isNoBoldFace()) {
			PhysicalFont regular = get(pf.getName());
			return (regular == null || regular == pf) ? null : getItalicForm(regular);
		}

		// look up the font in MicrosoftFontsRegistry
		MicrosoftFonts.Font msFont = MicrosoftFontsRegistry.getMsFonts().get(pf.getName() );
		
		if (msFont==null) {
			log.debug("No entry in MicrosoftFontsRegistry for: " + pf.getName());
			return siblingFace(pf, false, true);
		}
		
		if (msFont.getItalic()==null) {
			log.debug("No italic form for: " + pf.getName());
			return siblingFace(pf, false, true);
		}
		// We have to go via the file name, grrr..
		// since MicrosoftFonts.xml doesn't give the associate font name
		return registeredFace(msFont.getItalic().getMac(), msFont.getItalic().getFilename(),
				pf, false, true);
	}
	
	/** @deprecated since 17.2.0: no caller; the package's {@link Mapper#get} answers it. */
	@Deprecated
	public static String getPhysicalFont(OpcPackage wmlPackage, String fontName) {
		
		log.debug("looking for: " + fontName);

		if (!(wmlPackage instanceof WordprocessingMLPackage)) {
			log.error("Implement me for pptx4j");
			return null;
		}
		PhysicalFont pf = ((WordprocessingMLPackage)wmlPackage).getFontMapper().get(fontName);
		if (pf!=null) {
			log.debug("Font '" + fontName + "' maps to " + pf.getName() );
			return pf.getName();
		} else {
			log.warn("Font '" + fontName + "' is not mapped to a physical font. " );			
			return null;
		}		
	}	
	
	/**
	 * For XSL FO output of Webdings and the Wingdings fonts, 
	 * substitute a font known to contain the appropriate glyphs
	 * (if font is present). 
	 * @return the substitute, or null where this machine has none
	 */
	public static PhysicalFont getWDingsFont() {
		
		if (suitableFontWDings!=null) return suitableFontWDings;
		
		if (haveLookedForsuitableFontWFDings) {
			return null;
		} else { 
			haveLookedForsuitableFontWFDings = true; 
			suitableFontWDings = PhysicalFonts.get("Noto Sans Symbols 2 Regular");
			if (suitableFontWDings!=null) {
				log.info("Will use Noto Sans Symbols 2 Regular for most bullets");
				return suitableFontWDings;
			}
			suitableFontWDings = PhysicalFonts.get("Segoe UI Symbol");
			if (suitableFontWDings!=null) {
				log.info("Will use Segoe UI Symbol for bullets");
				return suitableFontWDings;
			}
			return null;
		}
	}
	private static PhysicalFont suitableFontWDings;
	private static boolean haveLookedForsuitableFontWFDings = false;

	/**
	 * For XSL FO output of Webdings and the Wingdings fonts, 
	 * most are in Noto Sans Symbols 2 Regular, but some ranges are not.
	 * This returns the font containing the remainder. 
	 * @return the second substitute, or null where this machine has none
	 */
	public static PhysicalFont getWDingsFont2() {
		
		/* The following ranges are in Noto Sans Symbols Regular:
		 * 
		 * Wingdings:    85-105, 128-149   [where is 83, 85, 87?]
		 * Wingdings 2:  105-126 [where is 87-88?]
		 * Wingdings 3:  102-109
		 * 
		 */
		
		if (suitableFontWDings2!=null) return suitableFontWDings2;
		
		if (haveLookedForsuitableFontWFDings2) {
			return null;
		} else { 
			haveLookedForsuitableFontWFDings2 = true; 
			suitableFontWDings2 = PhysicalFonts.get("Noto Sans Symbols Regular");
			if (suitableFontWDings2!=null) {
				log.info("Will use Noto Sans Symbols Regular for remaining bullets");
				return suitableFontWDings2;
			}
			suitableFontWDings2 = PhysicalFonts.get("Segoe UI Symbol");
			if (suitableFontWDings2!=null) {
				log.info("Will use Segoe UI Symbol for bullets");
				return suitableFontWDings2;
			}
			return null;
		}
	}
	private static PhysicalFont suitableFontWDings2;
	private static boolean haveLookedForsuitableFontWFDings2 = false;
	
	/**
	 * For XSL FO output of Symbol font, 
	 * substitute a font known to contain the appropriate glyphs
	 * (if font is present). 
	 * @return the substitute, or null where this machine has none
	 */
	public static PhysicalFont getSymbolFont() {
		
		if (suitableFontSymbol!=null) return suitableFontSymbol;
		
		if (haveLookedForsuitableFontSymbol) {
			return null;
		} else { 
			haveLookedForsuitableFontSymbol = true; 
			suitableFontSymbol = PhysicalFonts.get("DejaVu Serif");
			if (suitableFontSymbol!=null) {
				log.info("Will use DejaVu Serif for Symbol font");
				return suitableFontSymbol;
			}
			suitableFontSymbol = PhysicalFonts.get("Segoe UI Symbol");
			if (suitableFontSymbol!=null) {
				log.info("Will use Segoe UI Symbol for bullets");
				return suitableFontSymbol;
			}
			return null;
		}
	}
	private static PhysicalFont suitableFontSymbol;
	private static boolean haveLookedForsuitableFontSymbol = false;

	/**
	 * The <b>real</b> symbol font, where this machine has it: the face mapped for the
	 * name (the mapper's, else the installed face of that name) when its cmap is
	 * symbol-encoded - a (3,0) cmap holding the glyphs at U+F020-U+F0FF, as Symbol,
	 * Wingdings, Wingdings 2, Wingdings 3 and Webdings are encoded, and as an embedded
	 * copy of one of them is.  Such a face draws the document's own code points
	 * ({@link RunFontSelector} since 17.3.1), where the substitutes above draw Unicode
	 * replacements of them.  Null where the face mapped for the name is not
	 * symbol-encoded - a text font a mapper put in its place, or nothing at all - so that
	 * the mapped path is taken, as it was before.
	 *
	 * <p>Symbol-encoded is read off the face itself (glyphs at both U+F041 and U+F061,
	 * the capital and small letter positions every one of the five fonts has glyphs at),
	 * not off its name: a face a mapper or a user put under the name is drawn only if it
	 * has what a run in that font asks for, and a stray private-use glyph in a text font
	 * does not pass.  Measured on the five Windows faces and the Noto, DejaVu and
	 * Liberation sets (2026-10-04).</p>
	 *
	 * @param symbolFontName the document's font name (one SymbolMapper knows)
	 * @param mapper the document's mapper, or null to ask the installed fonts alone
	 * @return the face, or null
	 * @since 17.3.1
	 */
	public static PhysicalFont getSymbolEncodedFace(String symbolFontName, Mapper mapper) {

		if (symbolFontName==null) return null;
		PhysicalFont mapped = mapper==null ? null : mapper.get(symbolFontName);
		if (mapped!=null && isSymbolEncoded(mapped)) return mapped;
		PhysicalFont installed = get(symbolFontName);
		if (installed!=null && installed!=mapped && isSymbolEncoded(installed)) return installed;
		return null;
	}

	/** Whether the face's cmap is symbol-encoded (see {@link #getSymbolEncodedFace});
	 *  remembered per face, since it is asked per run.  @since 17.3.1 */
	public static boolean isSymbolEncoded(PhysicalFont pf) {
		if (pf==null) return false;
		Boolean known = symbolEncoded.get(pf);
		if (known!=null) return known.booleanValue();
		boolean is;
		try {
			is = GlyphCheck.hasCodepoint(pf, 0xF041) && GlyphCheck.hasCodepoint(pf, 0xF061);
		} catch (Exception e) {
			is = false;
		}
		symbolEncoded.put(pf, Boolean.valueOf(is));
		return is;
	}
	private static final Map<PhysicalFont, Boolean> symbolEncoded
			= new java.util.concurrent.ConcurrentHashMap<PhysicalFont, Boolean>();

	
	public static void main(String[] args) throws Exception {

		discoverPhysicalFonts();
		System.out.println("That should have listed your physical fonts (provided you have logging enabled).");
	}

	/**
	 * Detect fonts available in jars on classpath, under the path prefix
	 * {@code docx4j.fonts.PhysicalFonts.Jars.PathPrefix} names ("fonts" by default).
	 * You need to invoke this specifically if you want to do this.
	 *
	 * @return the number of font files walked
	 * @throws FOPException where a font file cannot be processed
	 * @since 11.5.8
	 */ 
	public final static int discoverJarFonts() throws URISyntaxException, IOException, FOPException {
		
		String pathPrefix = Docx4jProperties.getProperty("docx4j.fonts.PhysicalFonts.Jars.PathPrefix", "fonts");
		return discoverJarFonts(pathPrefix);
	}
	/**
	 * Detect fonts available in jars on classpath, under this path prefix.  Every
	 * classpath root which has the folder is walked, not just the first.
	 *
	 * @param pathPrefix eg "fonts", or "fonts-symbol" for the symbol jar alone
	 * @return the number of font files walked
	 * @throws FOPException where a font file cannot be processed
	 * @since 11.5.8
	 */ 
	public final static int discoverJarFonts(String pathPrefix) throws URISyntaxException, FOPException {
		
		// This method sets us up to be able to distribute a symbol fonts jar,
		// with fonts in say /symbolfonts, 
		// so invoking it does not load other fonts at say /fonts
		
		// First, discover all fonts in that path
		List<URL> list;
		try {
			
			list = getFontUrls(pathPrefix);
		} catch (IOException e) {
			//  java.nio.file.NoSuchFileException: fonts
			log.error(e.getMessage(), e);
			return 0;
		}
		for (URL u : list) {
			if (log.isDebugEnabled()) {
				log.debug(u.toString());
			}
			
			List<PhysicalFont>  pfList = PhysicalFonts.getPhysicalFont(null, u.toURI() );
			if (pfList==null) {
				continue; // problems....
			}
			PhysicalFonts.putPhysicalFonts(null, pfList);
		}
		
		return list.size();
		
	}

    private static ClassLoader safeGetClassLoader() {
        return AccessController.doPrivileged((PrivilegedAction<ClassLoader>) () -> {
            try {
                return InternalResourceResolver.class.getClassLoader();
            } catch (SecurityException ex) {
            	log.error(ex.getLocalizedMessage(), ex);
                return null;
            }
        });
    }    
	
	private static List<URL> getFontUrls(String pathPrefix) throws URISyntaxException, IOException {

		ClassLoader cl = safeGetClassLoader();
		if (cl==null) {
            return Collections.emptyList();
		}

		/* Every classpath root which has the folder, not the first one.  Until 17.2.0
		 * this used getResource(pathPrefix), which answers with ONE root - so of
		 * docx4j-export-fo-fonts-croscore and -crosextra, both of which put their fonts
		 * under fonts/, only whichever jar came first on the classpath was walked, and
		 * Arimo, Tinos and Cousine (or Carlito and Caladea) were never discovered.  On a
		 * headless deployment, where the jars are the whole font supply (the stock
		 * ubuntu, debian, fedora and alpine images ship no fonts at all), that left Times
		 * New Roman, Arial and Courier New with no metric substitute.  Found by CR-016
		 * phase 0c (2026-09-12). */
		List<URL> fontUrls = new ArrayList<URL>();
		for (java.util.Enumeration<URL> roots = cl.getResources(pathPrefix); roots.hasMoreElements(); ) {
			URI rootUri = roots.nextElement().toURI();
			if ("jar".equals(rootUri.getScheme())) {
				// JAR MODE: a FileSystem for the JAR structure (one may be open already if
				// another prefix of the same jar was walked before)
				FileSystem fileSystem;
				boolean close = true;
				try {
					fileSystem = FileSystems.newFileSystem(rootUri, Collections.emptyMap());
				} catch (java.nio.file.FileSystemAlreadyExistsException e) {
					fileSystem = FileSystems.getFileSystem(rootUri);
					close = false;
				}
				try {
					fontUrls.addAll(walkPathAndGetUrls(fileSystem.getPath(pathPrefix)));
				} finally {
					if (close) fileSystem.close();
				}
			} else {
				// IDE MODE: standard file system
				fontUrls.addAll(walkPathAndGetUrls(Paths.get(rootUri)));
			}
		}
		return fontUrls;
	}

    private static List<URL> walkPathAndGetUrls(Path path) throws IOException {
        try (Stream<Path> stream = Files.walk(path, 4 /* 1 wouldn't look in subfolders */ )) { 
            return stream
                .filter(p -> !Files.isDirectory(p)) // Skip the folder itself
                .filter(p -> {
                    // Check extension (Case Insensitive)
                    String name = p.getFileName().toString().toLowerCase();
                    return name.endsWith(".ttf") || name.endsWith(".otf");
                })
                .map(p -> {
                    // Convert Path -> URI -> URL
                    // This automatically handles "file:..." vs "jar:file:..."
                    try {
                        return p.toUri().toURL();
                    } catch (MalformedURLException e) {
                        throw new RuntimeException("Failed to convert path to URL", e);
                    }
                })
                .collect(Collectors.toList());
        }
    }	
	

}
