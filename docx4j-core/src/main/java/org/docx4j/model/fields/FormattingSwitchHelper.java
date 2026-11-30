package org.docx4j.model.fields;

import java.text.DateFormat;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.docx4j.Docx4jProperties;
import org.docx4j.model.listnumbering.NumberFormatter;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart;
import org.docx4j.wml.NumberFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Formats the string value of the field according to the three possible formatting switches:
 * 
 * + date-and-time-formatting-switch: \@ 
 * + numeric-formatting-switch: \#
 * + general-formatting-switch: \*
 * 
 * Note that the general-formatting-switch arguments CHARFORMAT and MERGEFORMAT are not handled here. 
 * It is the responsibility of the calling code to handle these.
 *  
 * @author alberto, jharrop
 *
 */
public class FormattingSwitchHelper {
	
	private static Logger log = LoggerFactory.getLogger(FormattingSwitchHelper.class);		

	/* http://office.microsoft.com/en-us/word-help/insert-and-format-field-codes-in-word-2010-HA101830917.aspx
	 * Switches:
	 * 
	 * Format switches (\*):
	 * Capitalization formats
     * \* Caps        Capitalizes the first letter of each word.
     * \* FirstCap    Capitalizes the first letter of the first word.
     * \* Upper       Capitalizes all letters.
     * \* Lower       Capitalizes none of the result; all letters are lowercase.
	 *
	 * Number formats
     * \* alphabetic   Lowercase alphabetic characters (a, b, c).
     * \* ALPHABETIC   Uppercase alphabetic characters (A, B, C).
     * \* Arabic       Arabic cardinal numerals (1, 2, 3).
	 * \* ArabicDash   Only PAGE! Arabic cardinal numerals surrounded by hyphen characters (- 1 -, - 2 -, - 3 -). 	
     * \* CardText     Lowercase Cardinal text (can be combined with capitalization formats).  (one, two, three).
     * \* DollarText   ........ For example, { = 9.20 + 5.35 \* DollarText \* Upper } displays FOURTEEN AND 55/100.
     * \* Hex          Hexadecimal numbers. 
     * \* OrdText      Lowercase Ordinal text (can be combined with capitalization formats).  (first, second, third)
     * \* Ordinal      Ordinal Arabic numerals (1st, 2nd, 3rd).  
     * \* roman        Lowercase Roman numerals (i, ii, iii). 
     * \* ROMAN        Uppercase Roman numerals (I, II, III). 
	 * 
	 * Character formats and protecting previously applied formats
	 * \* Charformat   This switch applies the formatting of the first letter of the field name to the entire result.  
	 * \* MERGEFORMAT  This switch applies the formatting of the previous result to the new result. 
	 * 
	 * Numeric format switch (\#):
	 * 
	 * 0 (zero)    This format item specifies the requisite numeric places to display in the result. If the result does not include a digit in that place, Word displays a 0 (zero). 
	 * #    This format item specifies the requisite numeric places to display in the result. If the result does not include a digit in that place, Word displays a space. 
	 * x    This format item drops digits to the left of the "x" placeholder. If the placeholder is to the right of the decimal point, Word rounds the result to that place.
	 * . (decimal point) This format item determines the decimal point position. (Use the decimal symbol that is specified as part of the regional settings in Control Panel.)
	 * , (digit grouping symbol) This format item separates a series of three digits. (Use the digit grouping symbol that is specified as part of the regional settings in Control Panel.)
	 * - (minus sign) This format item adds a minus sign to a negative result or adds a space if the result is positive or 0 (zero).
	 * + (plus sign) This format item adds a plus sign to a positive result, a minus sign to a negative result, or a space if the result is 0 (zero).
	 * %, $, *, and so on This format item includes the specified character in the result. 
	 * positive; negative[; zero] This format item specifies different number formats for a positive result, a negative result, and a 0 (zero) result, separated by semicolons. 
	 * `numbereditem` This format item displays the number of the preceding item that you numbered by using the Caption command (References tab, Captions group) or by inserting a SEQ field. 
	 *
	 * 
	 * 
	 * Date Time format switch (\@):
	 * Quotation marks are not required around simple date-time formats that do not include spaces or text
	 * 
	 * Month (upper case only)
     * M         Number without a leading 0 (zero) for single-digit months.
     * MM        Number with a leading 0 (zero) for single-digit months.
     * MMM       Three-letter abbreviation.
     * MMMM      Full name.
	 *
	 * Day (upper or lower case)
	 * d         Day of the month as a number without a leading 0 (zero) for single-digit days.
     * dd    	 Day of the month as a number with a leading 0 (zero) for single-digit days.
     * ddd       Day of the week as three-letter abbreviation.
     * dddd      Day of the week as its full name.
     * 
 	 * Year (upper or lower case)
	 * yy    	 Year as two digits with a leading 0 (zero) for years 01 through 09.
     * yyyy    	 Year as four digits.
	 * 
	 * Hours
	 * h        (12h) Hour without a leading 0 (zero) for single-digit hours.
	 * H        (24h) Hour without a leading 0 (zero) for single-digit hours.
     * hh 		(12h) Hour with a leading 0 (zero) for single-digit hours.
     * HH 		(24h) Hour with a leading 0 (zero) for single-digit hours.
	 * 
	 * Minutes
	 * m    	Minutes without a leading 0 (zero) for single-digit minutes.
     * mm       Minutes with a leading 0 (zero) for single-digit minutes.
	 * 
	 * Seconds
	 * s    	Seconds without a leading 0 (zero) for single-digit seconds.
     * ss       Seconds with a leading 0 (zero) for single-digit seconds.
	 * 
	 * AM/PM
	 * am/pm or AM/PM    Displays AM or PM as uppercase. 
	 * 
	 * Other Date Time items
	 * 'text'    Display any specified text in a date or time. Enclose the text in single quotation marks.
	 *           (How do you escape a single quote? - The example of the page above causes an error in word...)  
	 * character This format item includes the specified character in a date or time, such as a : (colon), - (hyphen), * (asterisk), or space. 
	 * `numbereditem`  Number of the preceding item that you numbered. 
	 * 
	 */
	
	protected static final ThreadLocal<Map<String, SimpleDateFormat>> DATE_FORMATS = new ThreadLocal<Map<String, SimpleDateFormat>>(){
	    protected Map<String, SimpleDateFormat> initialValue() {
	        HashMap<String, SimpleDateFormat> hashMap = new HashMap<String, SimpleDateFormat>();
	        hashMap.put(null, (SimpleDateFormat)SimpleDateFormat.getDateTimeInstance());
			return hashMap;
	    }
	};
	
	/** Conversion of page number formats to fo as defined 
	 * <ul>
	 * <li>in w:fldSimple</li>
	 * <li>in w:pgNumType w:fmt</li>
	 * </ul>
	 */
	protected static final String DEFAULT_FORMAT_PAGE_TO_FO = "1";
	//A marker for the NumberFormat.NONE - value
	protected static final String NONE_STRING = new String();
	protected static final Map<String, String> FORMAT_PAGE_TO_FO = new HashMap<String, String>();
	
	public static final int DECORATION_NONE = 0;
	public static final int DECORATION_DASH = 1;
	
	protected static final String MERGEFORMAT = "MERGEFORMAT";
	
    // constants
    protected static final String FO_PAGENUMBER_DECIMAL    = "1";       // '1'
    protected static final String FO_PAGENUMBER_LOWERALPHA = "a";    // 'a'
    protected static final String FO_PAGENUMBER_UPPERALPHA = "A";    // 'A'
    protected static final String FO_PAGENUMBER_LOWERROMAN = "i";    // 'i'
    protected static final String FO_PAGENUMBER_UPPERROMAN = "I";    // 'I'
    // digit based format tokens: the digit one of the target script, optionally
    // preceded by zeroes which give the minimum number of digits
    protected static final String FO_PAGENUMBER_THAI         = "\u0E51";  // THAI DIGIT ONE
    protected static final String FO_PAGENUMBER_DEVANAGARI   = "\u0967";  // DEVANAGARI DIGIT ONE
    protected static final String FO_PAGENUMBER_FULLWIDTH    = "\uFF11";  // FULLWIDTH DIGIT ONE
    protected static final String FO_PAGENUMBER_DECIMAL_ZERO = "01";      // '01', '02' ... '09', '10'

	protected static final Map<String, String> DATE_FORMAT_ITEMS_TO_JAVA = new HashMap<String, String>();
	
	static {
		FORMAT_PAGE_TO_FO.put("Arabic", FO_PAGENUMBER_DECIMAL);
		FORMAT_PAGE_TO_FO.put("ArabicDash", FO_PAGENUMBER_DECIMAL);
		FORMAT_PAGE_TO_FO.put("alphabetic", FO_PAGENUMBER_LOWERALPHA);
		FORMAT_PAGE_TO_FO.put("ALPHABETIC", FO_PAGENUMBER_UPPERALPHA);
		FORMAT_PAGE_TO_FO.put("roman", FO_PAGENUMBER_LOWERROMAN);
		FORMAT_PAGE_TO_FO.put("ROMAN", FO_PAGENUMBER_UPPERROMAN);

		FORMAT_PAGE_TO_FO.put(NumberFormat.NONE.value(), NONE_STRING); 		//"none"
		FORMAT_PAGE_TO_FO.put(NumberFormat.DECIMAL.value(), FO_PAGENUMBER_DECIMAL); 			// "decimal"
		FORMAT_PAGE_TO_FO.put(NumberFormat.NUMBER_IN_DASH.value(), FO_PAGENUMBER_DECIMAL);	//"numberInDash"
		FORMAT_PAGE_TO_FO.put(NumberFormat.LOWER_LETTER.value(), FO_PAGENUMBER_LOWERALPHA);		//"lowerLetter"
		FORMAT_PAGE_TO_FO.put(NumberFormat.UPPER_LETTER.value(), FO_PAGENUMBER_UPPERALPHA);		//"upperLetter"
		FORMAT_PAGE_TO_FO.put(NumberFormat.LOWER_ROMAN.value(), FO_PAGENUMBER_LOWERROMAN);		//"lowerRoman"
		FORMAT_PAGE_TO_FO.put(NumberFormat.UPPER_ROMAN.value(), FO_PAGENUMBER_UPPERROMAN);		//"upperRoman"
		FORMAT_PAGE_TO_FO.put(NumberFormat.THAI_NUMBERS.value(), FO_PAGENUMBER_THAI);		//"thaiNumbers"
		FORMAT_PAGE_TO_FO.put(NumberFormat.HINDI_NUMBERS.value(), FO_PAGENUMBER_DEVANAGARI);	//"hindiNumbers"
		FORMAT_PAGE_TO_FO.put(NumberFormat.DECIMAL_FULL_WIDTH.value(), FO_PAGENUMBER_FULLWIDTH);	//"decimalFullWidth"
		FORMAT_PAGE_TO_FO.put(NumberFormat.DECIMAL_FULL_WIDTH_2.value(), FO_PAGENUMBER_FULLWIDTH);	//"decimalFullWidth2"
		FORMAT_PAGE_TO_FO.put(NumberFormat.DECIMAL_HALF_WIDTH.value(), FO_PAGENUMBER_DECIMAL);	//"decimalHalfWidth"
		FORMAT_PAGE_TO_FO.put(NumberFormat.DECIMAL_ZERO.value(), FO_PAGENUMBER_DECIMAL_ZERO);	//"decimalZero"
		
		//Month
		DATE_FORMAT_ITEMS_TO_JAVA.put("M","M");			//Number without a leading 0 (zero) for single-digit months.
		DATE_FORMAT_ITEMS_TO_JAVA.put("MM","MM");		//Number with a leading 0 (zero) for single-digit months.
		DATE_FORMAT_ITEMS_TO_JAVA.put("MMM","MMM");		//Three-letter abbreviation.
		DATE_FORMAT_ITEMS_TO_JAVA.put("MMMM","MMMM");	//Full name.
		//Day
		DATE_FORMAT_ITEMS_TO_JAVA.put("d","d");			//Day of the month as a number without a leading 0 (zero) for single-digit days.
		DATE_FORMAT_ITEMS_TO_JAVA.put("D","d");			//see above
		DATE_FORMAT_ITEMS_TO_JAVA.put("dd","dd");		//Day of the month as a number with a leading 0 (zero) for single-digit days.
		DATE_FORMAT_ITEMS_TO_JAVA.put("DD","dd");		//see above	
		DATE_FORMAT_ITEMS_TO_JAVA.put("ddd","EEE");		//Day of the week as three-letter abbreviation.
		DATE_FORMAT_ITEMS_TO_JAVA.put("DDD","EEE");		//see above
		DATE_FORMAT_ITEMS_TO_JAVA.put("dddd","EEEE");	//Day of the week as its full name.
		DATE_FORMAT_ITEMS_TO_JAVA.put("DDDD","EEEE");	//see above
		//Year
		DATE_FORMAT_ITEMS_TO_JAVA.put("yy","yy");		//Year as two digits with a leading 0 (zero) for years 01 through 09.
		DATE_FORMAT_ITEMS_TO_JAVA.put("YY","yy");		//see above
		DATE_FORMAT_ITEMS_TO_JAVA.put("yyyy","yyyy");	//Year as four digits.
		DATE_FORMAT_ITEMS_TO_JAVA.put("YYYY","yyyy");	//see above
		//Hour
		DATE_FORMAT_ITEMS_TO_JAVA.put("h","h");			//(12h, 1-12) Hour without a leading 0 (zero) for single-digit hours. Was Java K (0-11) until 17.3.5: "0:05 PM" at noon (CR-058)
		DATE_FORMAT_ITEMS_TO_JAVA.put("H","H");			//(24h) Hour without a leading 0 (zero) for single-digit hours.
		DATE_FORMAT_ITEMS_TO_JAVA.put("hh","hh");		//(12h, 01-12) Hour with a leading 0 (zero) for single-digit hours.
		DATE_FORMAT_ITEMS_TO_JAVA.put("HH","HH");		//(24h) Hour with a leading 0 (zero) for single-digit hours.
		//Minute
		DATE_FORMAT_ITEMS_TO_JAVA.put("m","m");			//Minutes without a leading 0 (zero) for single-digit minutes.
		DATE_FORMAT_ITEMS_TO_JAVA.put("mm","mm");		//Minutes with a leading 0 (zero) for single-digit minutes.
		//Second
		DATE_FORMAT_ITEMS_TO_JAVA.put("s","s");			//Seconds without a leading 0 (zero) for single-digit seconds.
		DATE_FORMAT_ITEMS_TO_JAVA.put("ss","ss");		//Seconds with a leading 0 (zero) for single-digit seconds.
		//AM/PM
		//DATE_FORMAT_ITEMS_TO_JAVA.put("am/pm","a");		//Displays AM or PM as uppercase.
		//DATE_FORMAT_ITEMS_TO_JAVA.put("AM/PM","a");		//Displays AM or PM as uppercase. 
	}


	private static class FieldResultIsNotADateOrTimeException extends Exception {

		public FieldResultIsNotADateOrTimeException(){
			super();
		}
		public FieldResultIsNotADateOrTimeException(String string) {
			super(string);
		}
		public FieldResultIsNotADateOrTimeException(String string,Exception cause) {
			super(string,cause);
		}
	}
	
	private static class FieldResultIsNotANumberException extends Exception {

		public FieldResultIsNotANumberException(){
			super();
		}

		public FieldResultIsNotANumberException(String string) {
			super(string);
		}
	}
	
	public static String applyFormattingSwitch(WordprocessingMLPackage wmlPackage, FieldInstruction model, String value) throws Docx4JException {
		return applyFormattingSwitch(wmlPackage, model, value, null);
	}


	public static String applyFormattingSwitch(WordprocessingMLPackage wmlPackage, FieldInstruction model, String value, String lang) throws Docx4JException {
		// date-and-time-formatting-switch: \@ 
		Date date = null;
		try {
			String dtFormat = findFirstSwitchValue("\\@", model.getParameters(), true);
			if (dtFormat==null) {
				// SPECIFICATION: If no date-and-time-formatting-switch is present, 
				// a date or time result is formatted in an implementation-defined manner.
				
				// TODO .. analyse what Word does
				// for now, just leave as is
			} else if (dtFormat.equals("")) {
				// Verified with Word 2010 sp1 for DOCPROPERTY (very likely others are the same)
				return "Error! Switch argument not specified.";
			} else {
				log.debug("Applying date format " + dtFormat + " to " + value);
				date = getDate(model, value );
				
				// For \@ date formatting, Word seems to give same results for
				// DATE, DOCPROPERTY, and MERGEFIELD,
				// but to have a different code path for =
				
				// OK, its a date
				if ( "=".equals(model.getName())) {
					// For =, today's date is used!
					date = new Date();
				}
				if (date == null) {
					// unrecognised format: per the specification (as for the
					// not-a-date case below), the switch has no effect; see
					// DateFormatInferencer for the recognised formats.
					// Previously this NPE'd in DateFormat.format.
					log.warn("Field value '" + value
							+ "' is not in a date format DateFormatInferencer recognises; \\@ switch ignored");
				} else {
					value = formatDate(model, dtFormat, date, lang);
				}
			}
			
		} catch (FieldResultIsNotADateOrTimeException e) {
			// SPECIFICATION: If the result of a field is not a date or time,
			// the date-and-time-formatting-switch has no effect
		}
		
		// numeric-formatting-switch: \#
		double number=-1;
		if (date==null) {
			// It is not a date, so see whether it is a number
			
			String nFormat = findFirstSwitchValue("\\#", model.getParameters(), true);
			if (nFormat!=null) {
				
				if (nFormat.equals("") ) {
					return "Error! Switch argument not specified.";
					// Verified with Word 2010 sp1, for =, DOCPROPERTY, MERGEFIELD
					// TODO unless it looks like a bookmark, eg {=AA \#} ?
					
				} else {				
									
					try {				
						number = getNumber(wmlPackage, model, value);
					} catch (FieldResultIsNotANumberException e) {
						// Is value a bookmark?
						// If so TODO set value to bookmark contents
						//Otherwise
						log.debug(e.getMessage());
						// Word 2010 produces something like: "!Syntax Error"
						return "!Syntax Error";
					}
					
					value = formatNumber(model, nFormat, number, lang);

	
						// SPECIFICATION: If no numeric-formatting-switch is present, 
						// a numeric result is formatted without leading spaces or
						// trailing fractional zeros.  
						// If the result is negative, a leading minus sign is present.  
						// If the result is a whole number, no radix point is present.
	
						// We'll only honour this if the number is really a number.
						// Not, for example, CL.87559-p
	//					try {
	//						number = Double.parseDouble(value);
	//						value = formatNumber(model, "#.##########", number );
	//					} catch (Exception e) {
	//						log.debug(value + " is not a number");				
	//					}
						
						// That's commented out, because in reality (Word 2010 sp1), 
						// if there is no '\#', it is not treated as a number
					
				}
			}
		}
		
		// general-formatting-switch: \*
		// SPECIFICATION: A general-formatting-switch specifies a variety of
		// formats for a numeric or text result.  If the result type of a field
		// does not correspond to the format specified, this switch has no effect.
		
		//  Word 2010 can handle:
		//     \@ &quot;d 'de' MMMM 'de' yyyy  &quot; \* Upper"
		// (ie \@ and \* at same time)
		// but \@ must be before \*
		String gFormat = findFirstSwitchValue("\\*", model.getParameters(), false);		
		value = gFormat==null ? value : formatGeneral(model, gFormat, value );
		
		
		log.debug("Result -> " + value + "\n");
		
		return value;
	}
	
	private static Date getDate(FieldInstruction model, String dateStr) throws FieldResultIsNotADateOrTimeException {
		
		// eg 31/3/2013
		// Word's default format for date: 7/04/2013
		// and time: 11:05 AM		
		
		/* Word seems happy to parse dates in any of the following formats:
		 * 
		    <vt:lpwstr>13/4/2013</vt:lpwstr>
		    <vt:lpwstr>13/04/2013</vt:lpwstr>
		    <vt:lpwstr>13/04/13</vt:lpwstr>
		    <vt:lpwstr>13-04-2013</vt:lpwstr>
		    <vt:lpwstr>13/04/2013 11:05 AM</vt:lpwstr>
		    <vt:lpwstr>2013-08-19T00:00:00Z</vt:lpwstr>
		 * 
		 * Control Panel  > Region & Language > Formats determines whether Word 2010 interprets 11/12
		 * as 11 Dec, or 12 Nov.
		 * 
		 * But we'll use a docx4j property to control this. 
		 */
		
		// parse the string into a date.
		String inputFormat = DateFormatInferencer.determineDateFormat(dateStr);
		if (inputFormat==null) {
			log.debug("Unrecognised format; Can't parse " + dateStr);
			return null;
		} else {
			log.debug("Parsing with format: " + inputFormat);
			Date date = null;
			try {
				DateFormat dateTimeFormat = new SimpleDateFormat(inputFormat);
					// is this threadsafe in static method?
				
				return (Date)dateTimeFormat.parse(dateStr);
			} catch (ParseException e) {
				throw new FieldResultIsNotADateOrTimeException("Can't parse " + dateStr + " using format " + inputFormat,e);
			}
		}
	}

	private static double getNumber(WordprocessingMLPackage wmlPackage, FieldInstruction model, String value) throws FieldResultIsNotANumberException {
		
		WordprocessingMLPackage pkg = wmlPackage;
		String decimalSymbol=null;
		if (pkg!=null
				&& pkg.getMainDocumentPart().getDocumentSettingsPart()!=null) {
			
			DocumentSettingsPart docSettingsPart = pkg.getMainDocumentPart().getDocumentSettingsPart();
			if (docSettingsPart.getJaxbElement().getDecimalSymbol()!=null) {
				decimalSymbol = docSettingsPart.getJaxbElement().getDecimalSymbol().getVal();
			}
		}

		// For DOCPROPERTY field, and possibly some others, but not "=",
		// Word will parse "€180,000.00 EUR" as a number
		if ("DOCPROPERTY".equals(model.getName())
				|| "MERGEFIELD".equals(model.getName())) {
		
			// First, parse the value
			NumberExtractor nex = new NumberExtractor(decimalSymbol);
			try {
				value = nex.extractNumber(value);
			} catch (java.lang.IllegalStateException noMatch) {
				// There is no number in this string.
				// In this case Word just inserts the non-numeric text,
				// without attempting to format the number
				throw new FieldResultIsNotANumberException("No number in " + value);
			}
		}
		
		try {
			return Double.parseDouble(value);
		} catch (Exception e) {
			// TODO: is it a bookmark?
			
			throw new FieldResultIsNotANumberException();				
		}
	}
	
	/** The field's {@code \*} switch alone applied to a value (a formula's, already numerically formatted). @since 17.3.5 */
	static String applyGeneralSwitch(FieldInstruction model, String value) {
		String gFormat = findFirstSwitchValue("\\*", model.getParameters(), false);
		return gFormat == null ? value : formatGeneral(model, gFormat, value);
	}

	/**
	 * A numeric picture ({@code \#}) applied to a number, as Word applies it.
	 *
	 * <p>A picture of sections, {@code positive;negative[;zero]} (outside a quoted literal), is read by the number's
	 * sign: a negative number takes the second section, formatted on its magnitude (its own literals showing the sign),
	 * zero the third where there is one and otherwise the first, any other number the first; an empty section, or
	 * {@code ''}, is empty text; sections after the third are not read (Word round cr089-p9, CR-089's U18).  Before
	 * 17.3.8 docx4j read no sections: the picture was one pattern, refused at the negative's first literal.</p>
	 *
	 * <p>In a section, before the decimal point each {@code 0} is a digit and each {@code #} with no digit a space, the
	 * grouping comma dropped with the spaces it stands among, and a negative number's sign, where the picture has no
	 * {@code -} or {@code +} of its own, is written before its first digit: {@code $#,##0.00} gives {@code $-1,234.50},
	 * {@code $   0.00} and {@code $ 150.00} (rounds cr089-p9 and CR-067's merge probe, M08).  Before 17.3.8 docx4j made
	 * every place before the point the first one's kind and wrote the sign first ({@code -$1,234.50}, {@code $.00},
	 * {@code $150.00}).  After the point, and for {@code -} and {@code +}, it is as before (unmeasured).</p>
	 */
	static String formatNumber( FieldInstruction model, String wordNumberPattern, double dub, String lang)
		throws FieldFormattingException {

		/* Per the spec, if no numeric-formatting-switch is present, a numeric result is formatted
		 * without leading spaces or trailing fractional zeros.
		 * If the result is negative, a leading minus sign is present.
		 * If the result is a whole number, no radix point is present. */
		if ((wordNumberPattern == null) || (wordNumberPattern.length() == 0)) {
			wordNumberPattern = "0.##########"; // no leading space (the spec above)
		}

		List<String> sections = numberSections(wordNumberPattern);
		if (sections.size() > 1) {
			if (dub < 0) {
				return formatNumberSection(sections.get(1), -dub, lang);
			} else if (dub == 0 && sections.size() > 2) {
				return formatNumberSection(sections.get(2), dub, lang);
			}
			return formatNumberSection(sections.get(0), dub, lang);
		}
		return formatNumberSection(wordNumberPattern, dub, lang);
	}

	/** A numeric picture's sections, split at each {@code ;} outside a quoted literal (one where it holds none) */
	static List<String> numberSections(String picture) {
		List<String> sections = new ArrayList<String>();
		boolean inLiteral = false;
		int start = 0;
		for (int i = 0; i < picture.length(); i++) {
			char ch = picture.charAt(i);
			if (ch == '\'') {
				inLiteral = !inLiteral;
			} else if (ch == ';' && !inLiteral) {
				sections.add(picture.substring(start, i));
				start = i + 1;
			}
		}
		sections.add(picture.substring(start));
		return sections;
	}

	/** Marks a picture's {@code -} or {@code +} in its text before or after the number: where the sign goes */
	private static final char SIGN_ITEM = '';

	/** One section of a numeric picture (no {@code ;}) applied to a number */
	private static String formatNumberSection(String picture, double dub, String lang) throws FieldFormattingException {

		// the number's places, outside quoted literals: the first and last digit placeholder (0, # or x)
		int firstPlace = -1;
		int lastPlace = -1;
		boolean inLiteral = false;
		for (int i = 0; i < picture.length(); i++) {
			char ch = picture.charAt(i);
			if (ch == '\'') {
				inLiteral = !inLiteral;
			} else if (!inLiteral && (ch == '0' || ch == '#' || ch == 'x')) {
				if (firstPlace < 0) firstPlace = i;
				lastPlace = i;
			}
		}

		boolean javaStylePercent = Docx4jProperties.getProperty("docx4j.Fields.Numbers.JavaStylePercentHandling", false);
		if (firstPlace < 0) {
			// no number: the section's text alone (an empty section, or '', is empty text)
			StringBuilder text = new StringBuilder();
			literalText(picture, text);
			return signed(text.toString(), dub < 0);
		}

		// the number runs from its first place to its last, with a decimal point or grouping comma next to it
		int start = firstPlace;
		while (start > 0 && (picture.charAt(start - 1) == '.' || picture.charAt(start - 1) == ',')) start--;
		int end = lastPlace;
		while (end + 1 < picture.length() && (picture.charAt(end + 1) == '.' || picture.charAt(end + 1) == ',')) end++;

		StringBuilder before = new StringBuilder();
		boolean percent = literalText(picture.substring(0, start), before);
		StringBuilder after = new StringBuilder();
		percent |= literalText(picture.substring(end + 1), after);

		StringBuilder intPlaces = new StringBuilder(); // 0 and # before the point, in order
		StringBuilder fraction = new StringBuilder(); // the places after the point, as a DecimalFormat pattern
		boolean point = false;
		boolean grouping = false;
		boolean encounteredX = false;
		char fillerAfterDecimalPoint = '\0';
		int round = 0;
		for (int i = start; i <= end; i++) {
			char ch = picture.charAt(i);
			if (ch == '.') {
				if (point) throw new FieldFormattingException("Two decimal points in " + picture);
				point = true;
			} else if (ch == ',') {
				if (point) throw new FieldFormattingException("A grouping comma after the decimal point in " + picture);
				grouping = true;
			} else if (ch == 'x') {
				if (!point) throw new FieldFormattingException("TODO implement 'x' digit dropper before decimal point ");
				encounteredX = true;
				round++; // we honour the last
				if (fillerAfterDecimalPoint == '\0') {
					fillerAfterDecimalPoint = '#'; // replacing x, and now we're committed to that
				}
				fraction.append(fillerAfterDecimalPoint);
			} else if (ch == '0' || ch == '#') {
				if (point) {
					round++;
					// after the point, a uniform filler: the first one's kind (as before 17.3.8; unmeasured)
					if (fillerAfterDecimalPoint == '\0') fillerAfterDecimalPoint = ch;
					fraction.append(fillerAfterDecimalPoint);
				} else {
					intPlaces.append(ch);
				}
			} else {
				// a literal, a space, a sign or a symbol between the number's places
				throw new FieldFormattingException("Can't format arbitrary character between [0|#]* ");
			}
		}

		if (intPlaces.length() < 1) {
			/*
			 * Word loses the negative sign!
			 *
				=-0.75 \# .###x
				WORD: .75

				=-.75 \# .###x
				WORD: .75

				=-0.75 \# .###
				WORD: .75

				=-.75 \# .###
				WORD: .75

				=-0.75 \# .000
				WORD: .750

				=-.75 \# .000
				WORD: .750

			 * Word returns the fractional part only!

				=95.4 \# .00
				WORD: .40

				=95.4 \# .##
				WORD: .4

				=95.4 \# $###.00
				 OK
			 */
			if ( (dub<0) // Word loses the negative sign!
					|| (dub>=1) ) // Word returns the fractional part only!
				throw new FieldFormattingException("Refusing to replicate Word anomolous result. ");
		}

		DecimalFormatSymbols symbols = (lang == null) ? DecimalFormatSymbols.getInstance()
				// lang is eg "fr-CA"  IETF BCP 47 tag
				: new DecimalFormatSymbols(localeforLanguageTag(lang));
		double magnitude = Math.abs(dub);
		if (percent && javaStylePercent) magnitude = magnitude * 100;

		// the digits, rounded to the places after the point (DecimalFormat, as before 17.3.8)
		DecimalFormat formatter = new DecimalFormat(fraction.length() > 0 ? "0." + fraction : "0", symbols);
		formatter.setGroupingUsed(false);
		if (encounteredX) formatter.setMaximumFractionDigits(round);
		String digits = formatter.format(magnitude);
		int sep = digits.indexOf(symbols.getDecimalSeparator());
		String intDigits = sep < 0 ? digits : digits.substring(0, sep);
		String fracDigits = sep < 0 ? null : digits.substring(sep + 1);
		if (intDigits.length() == 1 && intDigits.charAt(0) == symbols.getZeroDigit()) intDigits = ""; // no digit before the point

		// before the point: the digits from the right, then each 0 left a zero and each # a space
		int places = intPlaces.length();
		int n = Math.max(places, intDigits.length());
		StringBuilder number = new StringBuilder();
		int digitsWritten = 0;
		for (int i = 0; i < n; i++) {
			char c;
			if (i < intDigits.length()) {
				c = intDigits.charAt(intDigits.length() - 1 - i);
			} else if (intPlaces.charAt(places - 1 - i) == '0') {
				c = symbols.getZeroDigit();
			} else {
				c = ' ';
			}
			if (c != ' ' && grouping && digitsWritten > 0 && digitsWritten % 3 == 0) {
				number.append(symbols.getGroupingSeparator());
			}
			number.append(c);
			if (c != ' ') digitsWritten++;
		}
		number.reverse();
		if (fracDigits != null) {
			number.append(symbols.getDecimalSeparator()).append(fracDigits);
		} else if (point && fraction.length() == 0) {
			number.append(symbols.getDecimalSeparator());
		}

		boolean negative = dub < 0;
		String text = before.toString() + number + after;
		if (negative && text.indexOf(SIGN_ITEM) < 0) {
			// the sign before the first digit (Word: $-1,234.50)
			int first = 0;
			while (first < number.length() && number.charAt(first) == ' ') first++;
			number.insert(first, '-');
			text = before.toString() + number + after;
		}
		return signed(text, negative);
	}

	/** The picture's - or + (marked {@link #SIGN_ITEM}): the first one a negative number's sign, the others nothing */
	private static String signed(String text, boolean negative) {
		int at = text.indexOf(SIGN_ITEM);
		if (at < 0) return text;
		StringBuilder sb = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c != SIGN_ITEM) sb.append(c);
			else if (i == at && negative) sb.append('-');
		}
		return sb.toString();
	}

	/**
	 * A numeric picture's text before or after its number: quoted literals without their quotes, - and + marked as the
	 * sign's place, any other character itself.  True where it holds a % outside quotes (a Java-style percentage,
	 * under docx4j.Fields.Numbers.JavaStylePercentHandling).
	 */
	private static boolean literalText(String picture, StringBuilder out) {
		boolean inLiteral = false;
		boolean percent = false;
		for (int i = 0; i < picture.length(); i++) {
			char ch = picture.charAt(i);
			if (ch == '\'') {
				inLiteral = !inLiteral;
			} else if (inLiteral) {
				out.append(ch);
			} else if (ch == '-' || ch == '+') {
				out.append(SIGN_ITEM);
			} else {
				if (ch == '%') percent = true;
				out.append(ch);
			}
		}
		return percent;
	}
	
	/**
	 * Substitute for Java 7's Locale.forLanguageTag
	 * 
	 * @param locale
	 * @return
	 */
	private static Locale localeforLanguageTag(String locale) {
		
		// Adapted from http://stackoverflow.com/a/15238594/1031689
		log.debug(locale + " to Locale");
		
		String parts[] = locale.split("-", -1);
		if (parts.length == 1) {
			return new Locale(parts[0]);
		} else if (parts.length == 2
//				|| (parts.length == 3 && parts[2].startsWith("#"))
				) {
			return new Locale(/* language */parts[0], /* country */parts[1]);
		} else {
			return new Locale(parts[0], parts[1], parts[2]);
		}
	}	
	
	private static void appendNumberItem(StringBuilder buffer, String dateItem) {
		// identity for now		
		buffer.append(dateItem);
	}
	

	private static String formatGeneral( FieldInstruction model, String format, String value) {
		// Note that the general-formatting-switch arguments CHARFORMAT and MERGEFORMAT
		// are not handled here. It is the responsibility of the calling code
		// to handle these.
		
		if ( format.equals("")) {
			return "Error! Switch argument not specified.";
		}
//		// so:
//		if ( format.equals("")) {
//			return value;
//		}
		
		// TODO: handle the SMALLCAPS exception!
		
		log.debug("Applying general format " + format + " to " + value);

		if (format.toUpperCase().contains("CAPS") ) {
			String[] bits = value.split(" ");
			StringBuffer sb = new StringBuffer();
			for (int i= 0; i<bits.length; i++) {
//				System.out.println("'" + bits[i] + "'");
				if (i>0) sb.append(" ");
				sb.append(firstCap(bits[i]));
				
				// TODO: test what Word does with whitespace
			}
			return sb.toString();
		}
		
		if (format.toUpperCase().contains("FIRSTCAP") ) {
			return firstCap(value);
		}
		
		if (format.toUpperCase().contains("UPPER") ) {
			return value.toUpperCase();
		}

		if (format.toUpperCase().contains("LOWER") ) {
			return value.toLowerCase();
		}
		
		if ("ARABIC".equals(format)) {
			
			return NumberFormatter.getCurrentValueFormatted(NumberFormat.DECIMAL, value);
			
		} else if ("Roman".equals(format)) {
			// formats a numeric result using uppercase Roman numerals. 
			return NumberFormatter.getCurrentValueFormatted(NumberFormat.UPPER_ROMAN, value);

		} else if ("roman".equals(format)) {
			// formats a numeric result using lowercase Roman numerals. 
			return NumberFormatter.getCurrentValueFormatted(NumberFormat.LOWER_ROMAN, value);

		}
		
		log.debug("Ignoring format: " + format);
		// This method does not currently handle:
		// alphabetic, arabic, cardtext, dollartext, hex, ordtext, ordinal, or roman
		// so throw unimplemented, else 
		// mimic Word by including value "Error! Unknown switch argument" 
		
		return value;
	}
	
	private static String firstCap(String value) {
		
		if (value == null || value.length()==0) {
			return "";
		} else if (value.length()==1) {
			return value.substring(0, 1).toUpperCase();
		} else if (value.startsWith("\"")) { 
			return "\"" +  value.substring(1, 2).toUpperCase() + value.substring(2).toLowerCase();
		} else { // (value.length()>1) 
			return value.substring(0, 1).toUpperCase() + value.substring(1).toLowerCase();
		}
		
	}
	
	
	/** Conversion of the word page number format to the fo page number format.
	 *  
	 * @param wordName word page number format
	 * @return null if the wordName is null, the correspondig fo value if present or a default.
	 */
	public static String getFoPageNumberFormat(String wordName) {
	String ret = null;
		if ((wordName != null) && (wordName.length() > 0)) {
			ret = FORMAT_PAGE_TO_FO.get(wordName);
			if (ret == null) {
				ret = DEFAULT_FORMAT_PAGE_TO_FO;
			}
			else if (ret == NONE_STRING) {
				ret = null;
			}
		}
		return ret;
	}
	
	/** Check if the page number format has a decoration (eg. dash).
	 *  
	 * @param wordName word page number format
	 * @return decoration type (one of the DECORATION_xxx constants).
	 */
	public static int getFoPageNumberDecoration(String wordName) {
	int ret = DECORATION_NONE;
		if ((wordName != null) && (wordName.length() > 0)) {
			if ("ArabicDash".equals(wordName) || 
			   NumberFormat.NUMBER_IN_DASH.value().equals(wordName)) {
				ret = DECORATION_DASH;
			}
		}
		return ret;
	}
	
	public static String getFldSimpleName(String instr) {
	String ret = null;
	int startValue = 0;
	int endValue = -1;	
		if ((instr != null) && (instr.length() > 0)) {
			while ((startValue < instr.length()) && 
				   (instr.charAt(startValue) == ' ')) startValue++;
			endValue = startValue;
			while ((endValue < instr.length()) && 
					   (instr.charAt(endValue) != ' ')) endValue++;
			if (startValue < instr.length()) {
				ret = instr.substring(startValue, endValue).toUpperCase();
			}
		}
		return ret;
	}
	
	public static String convertDatePattern(String wordDatePattern) {
	StringBuilder buffer = new StringBuilder(32);
	int valueStart = -1;
	int idx = 0;
	int idx2 = 0;
	char ch = '\0';
	char lastCh = '\0';
	boolean inLiteral = false;
		if ((wordDatePattern != null) && (wordDatePattern.length() > 0)) {
			while (idx < wordDatePattern.length()) {
				ch = wordDatePattern.charAt(idx);
				if (ch == '\'') {
					if (inLiteral) {
						buffer.append(wordDatePattern.substring(valueStart, idx)); //ignore closing '
						idx2 = idx + 1; //skip '
						while ((idx2 < wordDatePattern.length()) && 
							   (wordDatePattern.charAt(idx2) == ' ')) {
							buffer.append(' ');
							idx2++;
						}
						buffer.append('\'');
						idx = idx2 - 1;
						inLiteral = false;
						valueStart = -1;
					}
					else {
						if (valueStart > -1) {
							appendDateItem(buffer, wordDatePattern.substring(valueStart, idx));
						}
						inLiteral = true;
						valueStart = idx;
					}
				}
				else if (!inLiteral) {
					if (lastCh != ch) {
						if (valueStart > -1) {
							appendDateItem(buffer, wordDatePattern.substring(valueStart, idx));
						}
						valueStart = idx;
						lastCh = ch;
					}
					if (((ch=='a') || (ch=='A')) && 
						 (isAMPM(wordDatePattern, idx))) {
						buffer.append('a');
						idx += 4;
						lastCh='\0';
						valueStart = -1;
					}
				}
				idx++;
			}
		}
		if (valueStart > -1) {
			appendDateItem(buffer, wordDatePattern.substring(valueStart));
		}
		return buffer.toString();
	}

	private static boolean isAMPM(String wordDatePattern, int idx) {
	int i=idx;
		//The a(A) of am/pm (AM/PM) doesn't need to be checked,
		//it was the reason why this got called.
		return (
				(idx + 4 < wordDatePattern.length()) &&
				((wordDatePattern.charAt(++i) == 'm') || (wordDatePattern.charAt(i) == 'M')) &&
				( wordDatePattern.charAt(++i) == '/') &&
				((wordDatePattern.charAt(++i) == 'p') || (wordDatePattern.charAt(i) == 'P')) &&
				((wordDatePattern.charAt(++i) == 'm') || (wordDatePattern.charAt(i) == 'M'))
				);
	}

	private static void appendDateItem(StringBuilder buffer, String dateItem) {
		String javaVal = DATE_FORMAT_ITEMS_TO_JAVA.get(dateItem);
		buffer.append(javaVal != null ? javaVal : dateItem);
	}
	
	public static String formatDate(FieldInstruction model) {
		return formatDate(model, new Date());
	}
	
	public static String formatDate(FieldInstruction model, Date date) {
		return formatDate(model, date, null);
	}

	/**
	 * A {@code DATE}, {@code TIME} or {@code PRINTDATE} field in the document's own
	 * language.
	 *
	 * <p>Word writes the month and day names of the field's language, not of the machine
	 * the file is opened on.  Measured against Word 365 on two Turkish documents whose
	 * {@code DATE} carries {@code \@ "d MMMM yyyy"}: Word prints "6 Eyl&uuml;l 2026"
	 * and the extent is 270.1..325.1, where docx4j printed "7 September 2026" at
	 * 256.5..338.8; a German one has Word's "06. Sep." against our "07. Sept." (CLDR's
	 * German abbreviation is not Word's).  The date itself is the day the PDF is made in
	 * both, which is why the extent rather than the text is the measurement.</p>
	 *
	 * @param lang a BCP&nbsp;47 / {@code w:lang} tag, or null for the platform default
	 * @since 17.1.0
	 */
	public static String formatDate(FieldInstruction model, Date date, String lang) {

		String format = findFirstSwitchValue("\\@", model.getParameters(), true);
		return formatDate(model, format, date, lang);
	}

	public static String formatDate(FieldInstruction model, String format, Date date) {
		return formatDate(model, format, date, null);
	}

	/**
	 * A date in Word's date picture language ({@code d MMMM yyyy}, {@code h:mm am/pm}: the DATE field's
	 * {@code \@} switch, ECMA-376 17.16.4.1, and a date content control's {@code w:dateFormat},
	 * 17.5.2.9), in the language's month, weekday and AM/PM names. Null or empty {@code lang}
	 * formats in the platform default, as the field path does.
	 *
	 * @param wordFormat Word's picture; empty or null gives the platform's short date
	 * @param lang a BCP 47 / {@code w:lang} tag such as {@code de-DE}, or null
	 * @since 17.3.5 (CR-058)
	 */
	public static String formatDate(String wordFormat, Date date, String lang) {
		if (wordFormat == null || wordFormat.isEmpty()) {
			return SimpleDateFormat.getDateInstance(SimpleDateFormat.SHORT).format(date);
		}
		SimpleDateFormat simpleDateFormat = getSimpleDateFormat(lang == null || lang.trim().isEmpty() ? null : lang.trim());
		simpleDateFormat.applyPattern(convertDatePattern(wordFormat));
		return simpleDateFormat.format(date);
	}
	
	private static String formatDate(FieldInstruction model, String format, Date date, String lang) {
		return formatDate(model, format, date, lang, null);
	}

	/**
	 * {@link #formatDate(FieldInstruction, Date, String)} in the given zone (the package's client zone, CR-067 D12);
	 * null is the JVM's default, as before.
	 *
	 * @since 17.3.5
	 */
	public static String formatDate(FieldInstruction model, Date date, String lang, java.util.TimeZone zone) {
		String format = findFirstSwitchValue("\\@", model.getParameters(), true);
		return formatDate(model, format, date, lang, zone);
	}

	private static String formatDate(FieldInstruction model, String format, Date date, String lang, java.util.TimeZone zone) {
		DateFormat dateFormat = null;
		if ((format != null) && (format.length() > 0)) {
			SimpleDateFormat simpleDateFormat = getSimpleDateFormat(lang);
			simpleDateFormat.applyPattern(convertDatePattern(format));
			dateFormat = simpleDateFormat;
		}
		else {
			dateFormat = ((model.getName() != null && model.getName().indexOf("DATE") > -1) ? 
						  SimpleDateFormat.getDateInstance(SimpleDateFormat.SHORT) :
					      SimpleDateFormat.getTimeInstance(SimpleDateFormat.SHORT)); 
		}
		// the thread's cached format is shared by every caller on the thread: set the zone every time
		dateFormat.setTimeZone(zone == null ? java.util.TimeZone.getDefault() : zone);
		return dateFormat.format(date);
	}
	
	public static boolean hasSwitch(String switchDef, List<String> fldParameters) {
		return (findSwitch(switchDef, 0, fldParameters) > -1);
	}
	
	public static String findFirstSwitchValue(String switchDef, List<String> fldParameters, boolean ignoreMergeformat) {
		int pos = findSwitch(switchDef, 0, fldParameters);
		String switchValue = null;
		if (pos > -1) {
			switchValue = getSwitchValue(pos + 1, fldParameters);
			if (MERGEFORMAT.equals(switchValue) && ignoreMergeformat) {
				switchValue = null;
				pos = findSwitch(switchDef, pos + 1, fldParameters);
				if (pos > -1) {
					switchValue = getSwitchValue(pos + 1, fldParameters);
				}
			}
			// switch was found, so return empty value
			switchValue = switchValue==null ? "" : switchValue;
		}
		return switchValue;
	}
	
	public static String getSwitchValue(int pos, List<String> fldParameters) {
	String ret = null;
		if ((fldParameters != null) && (pos > -1) && (pos < fldParameters.size())) {
			ret = fldParameters.get(pos);
			if ((ret.length() > 1) && 
				(ret.charAt(0) == '"') && 
				(ret.charAt(ret.length() - 1) == '"')) {
				ret = ret.substring(1, ret.length() - 1);
			}
		}
		if ((ret != null) && (ret.length() > 0) && (ret.charAt(0) == '\\')) {
			//don't return a switch as a switch value;
			ret = null;
		}
		return ret;
	}

	public static List<String> findAllSwitchValues(String switchDef, List<String> fldParameters) {
	List<String> ret = null;
	int pos = 0;
		while ((pos = findSwitch(switchDef, pos, fldParameters)) > -1) {
			if (ret == null) {
				ret = new ArrayList<String>();
			}
			pos++;
			ret.add(getSwitchValue(pos, fldParameters));
		}
		return ret;
	}

	public static int findSwitch(String switchDef, int startPos, List<String> fldParameters) {
	int ret = -1;
		if ((fldParameters != null) && (!fldParameters.isEmpty())) {
			for (int i=startPos; i<fldParameters.size(); i++) {
				if (switchDef.equals(fldParameters.get(i))) {
					return i;
				}
			}
		}
		return -1;
	}
	
	/**
	 * @param language abbreviation like "fr-CA", 
	 * @return SimpleDateFormat instance for specified language
	 * if null will @return SimpleDateFormat.getDateTimeInstance()
	 */
	private static SimpleDateFormat getSimpleDateFormat(String lang) {
		Map<String, SimpleDateFormat> dateFormatsMap = DATE_FORMATS.get();
		SimpleDateFormat dateFormat = dateFormatsMap.get(lang);
		if (dateFormat == null) {
			// dateFormat = (SimpleDateFormat)SimpleDateFormat.getDateTimeInstance(DateFormat.DEFAULT, 0, Locale.forLanguageTag(lang));
			// Be Java 6 compatible
			dateFormat = (SimpleDateFormat)SimpleDateFormat.getDateTimeInstance(DateFormat.DEFAULT, 0, 					
					localeforLanguageTag(lang));
			dateFormat.setDateFormatSymbols(wordAmPm(wordMonthAbbreviations(dateFormat.getDateFormatSymbols()), lang));
			dateFormatsMap.put(lang, dateFormat);
		}
		return dateFormat;
	}

	/**
	 * Word's abbreviated month names carry no trailing period, and the format string
	 * supplies the punctuation around them.
	 *
	 * <p>CLDR's do carry one in several languages, so a German {@code dd". "MMM". "yyyy}
	 * came out "07. Sep.. 2026" against Word's "06. Sep." once the field was formatted in
	 * the document's own language.  Trimming the abbreviation is what Word does; the full
	 * names ({@code MMMM}) are untouched.</p>
	 *
	 * @since 17.1.0
	 */
	/**
	 * Word's {@code am/pm} and {@code AM/PM} both display the upper-case names ("9 AM", "5 PM"; measured
	 * in Word 365 with {@code en-AU}, whose CLDR data has "am"/"pm", on a bound date control's
	 * {@code h:mm am/pm}: "2:05 AM", 2026-10-23, CR-058). The locale's names, upper-cased in the locale.
	 *
	 * @since 17.3.5
	 */
	private static java.text.DateFormatSymbols wordAmPm(java.text.DateFormatSymbols symbols, String lang) {
		String[] ampm = symbols.getAmPmStrings();
		String[] upper = new String[ampm.length];
		Locale locale = localeforLanguageTag(lang);
		for (int i = 0; i < ampm.length; i++) upper[i] = ampm[i] == null ? null : ampm[i].toUpperCase(locale);
		symbols.setAmPmStrings(upper);
		return symbols;
	}

	private static java.text.DateFormatSymbols wordMonthAbbreviations(java.text.DateFormatSymbols symbols) {
		String[] months = symbols.getShortMonths();
		String[] trimmed = new String[months.length];
		for (int i = 0; i < months.length; i++) {
			String m = months[i];
			while (m != null && m.endsWith(".")) m = m.substring(0, m.length() - 1);
			trimmed[i] = m;
		}
		symbols.setShortMonths(trimmed);
		return symbols;
	}
	
	// ---- the FldSimpleModel forms, deprecated since 17.3.5 (CR-067 D2): FieldInstruction replaces FldSimpleModel

	/** @deprecated since 17.3.5, {@link #applyFormattingSwitch(WordprocessingMLPackage, FieldInstruction, String)} */
	@Deprecated
	public static String applyFormattingSwitch(WordprocessingMLPackage wmlPackage, FldSimpleModel model, String value) throws Docx4JException {
		return applyFormattingSwitch(wmlPackage, model.toInstruction(), value, null);
	}

	/** @deprecated since 17.3.5, {@link #applyFormattingSwitch(WordprocessingMLPackage, FieldInstruction, String, String)} */
	@Deprecated
	public static String applyFormattingSwitch(WordprocessingMLPackage wmlPackage, FldSimpleModel model, String value, String lang) throws Docx4JException {
		return applyFormattingSwitch(wmlPackage, model.toInstruction(), value, lang);
	}

	/** @deprecated since 17.3.5, {@link #formatDate(FieldInstruction)} */
	@Deprecated
	public static String formatDate(FldSimpleModel model) {
		return formatDate(model.toInstruction());
	}

	/** @deprecated since 17.3.5, {@link #formatDate(FieldInstruction, Date)} */
	@Deprecated
	public static String formatDate(FldSimpleModel model, Date date) {
		return formatDate(model.toInstruction(), date);
	}

	/** @deprecated since 17.3.5, {@link #formatDate(FieldInstruction, Date, String)} */
	@Deprecated
	public static String formatDate(FldSimpleModel model, Date date, String lang) {
		return formatDate(model.toInstruction(), date, lang);
	}

	/** @deprecated since 17.3.5, {@link #formatDate(FieldInstruction, String, Date)} */
	@Deprecated
	public static String formatDate(FldSimpleModel model, String format, Date date) {
		return formatDate(model.toInstruction(), format, date);
	}
}
