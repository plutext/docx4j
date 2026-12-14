package org.docx4j.fonts;

/**
 * Certain fonts have CJK names in a docx.
 * However, in Win 7 (English locale at least), the font names are in English.
 * So this class translates the docx CJK font name to a physical font name.
 *  
 * @author jharrop
 *
 */
public class CJKToEnglish {
	
	/**
	 * Convert a CJK font name (as used in docx) to an English font name
	 * (as used on Win 7, English locale at least).
	 * 
	 * @param fontName the name as the docx writes it
	 * @return the English name, or null where this isn't one of the names we know
	 */
	public static String toEnglish(String fontName) {
		
		// Special cases; there are more; see http://en.wikipedia.org/wiki/List_of_CJK_fonts
		if (fontName.equals("ＭＳ ゴシック")) {
//	        <a:font script="Jpan" typeface="ＭＳ ゴシック"/>
			return "MS Gothic";
		} else if (fontName.equals("ＭＳ 明朝")) {			
			return "MS Mincho";
		} else if (fontName.equals("맑은 고딕")) {
//	        <a:font script="Hang" typeface="맑은 고딕"/>
			return "Malgun Gothic";
		} else if (fontName.equals("宋体")) {
//	        <a:font script="Hans" typeface="宋体"/>
			return "SimSun"; 			
		} else if (fontName.equals("新細明體")) { 
			return "PMingLiU"; // according to http://zh.wikipedia.org/wiki/%E5%AE%8B%E4%BD%93
		} else if (fontName.equals("游明朝")) {
			// the 2023 Office theme's Jpan and Hans faces (17.3.9)
			return "Yu Mincho";
		} else if (fontName.equals("游ゴシック Light")) {
			return "Yu Gothic Light";
		} else if (fontName.equals("游ゴシック")) {
			return "Yu Gothic";
		} else if (fontName.equals("等线")) {
			return "DengXian";
		} else if (fontName.equals("等线 Light")) {
			return "DengXian Light";
		} else if (fontName.equals("微软雅黑")) {
			// a header named it so, with no fontTable entry: Word for Mac draws Microsoft YaHei (17.3.9)
			return "Microsoft YaHei";
		} else {
			return null;
		}		
	}

}
