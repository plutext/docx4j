package org.docx4j.model.fields;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.Docx4jProperties;
import org.docx4j.model.listnumbering.NumberFormatter;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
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


	/**
	 * The field's switches applied to its value: {@code \@} (the names in {@code lang}), {@code \#} (in the
	 * document's number symbols, {@link Formula.Symbols#of}), then {@code \*}.
	 */
	public static String applyFormattingSwitch(WordprocessingMLPackage wmlPackage, FieldInstruction model, String value, String lang) throws Docx4JException {
		return applyFormattingSwitch(wmlPackage, model, value, lang, null);
	}

	/**
	 * The field's switches applied to its value, its numbers in the given symbols (null: the document's,
	 * {@link Formula.Symbols#of}): a numeric result read with them, and a {@code \#} picture's point and grouping
	 * theirs, whatever {@code lang} (CR-089 phase 10).
	 *
	 * @param lang the language of a date's names ({@code \@}), or null
	 * @since 17.3.8
	 */
	public static String applyFormattingSwitch(WordprocessingMLPackage wmlPackage, FieldInstruction model, String value, String lang,
			Formula.Symbols symbols) throws Docx4JException {
		return applyFormattingSwitch(wmlPackage, model, value, lang, symbols, null);
	}

	/**
	 * The field's switches applied to its value, in the context's package, telling the context what Word shows where
	 * that is known to be something else ({@link FieldContext#getWordShows()}).
	 *
	 * @since 17.3.10
	 */
	public static String applyFormattingSwitch(FieldContext context, FieldInstruction model, String value) throws Docx4JException {
		return applyFormattingSwitch(context.getPackage(), model, value, null, null, context);
	}

	private static String applyFormattingSwitch(WordprocessingMLPackage wmlPackage, FieldInstruction model, String value, String lang,
			Formula.Symbols symbols, FieldContext context) throws Docx4JException {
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
						if (symbols == null) symbols = Formula.Symbols.of(wmlPackage);
						number = getNumber(model, value, symbols);
					} catch (FieldResultIsNotANumberException e) {
						// Is value a bookmark?
						// If so TODO set value to bookmark contents
						//Otherwise
						log.debug(e.getMessage());
						// Word 2010 produces something like: "!Syntax Error"
						return "!Syntax Error";
					}
					
					value = formatNumber(model, nFormat, number, symbols);

	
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
		if (symbols == null && hasNumberFormat(model)) symbols = Formula.Symbols.of(wmlPackage);
		value = applyGeneralSwitch(model, value, symbols, context);
		
		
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

	/**
	 * A field's result as a number, in the document's symbols: a DOCPROPERTY's or MERGEFIELD's the first number in
	 * its text ({@link NumberExtractor}: Word reads "€180,000.00 EUR" as one); any other's the whole text as an
	 * operand is read ({@link Formula#number}), else as a Java double (as before 17.3.8).
	 */
	private static double getNumber(FieldInstruction model, String value, Formula.Symbols symbols) throws FieldResultIsNotANumberException {

		// For DOCPROPERTY field, and possibly some others, but not "=",
		// Word will parse "€180,000.00 EUR" as a number
		if ("DOCPROPERTY".equals(model.getName())
				|| "MERGEFIELD".equals(model.getName())) {
		
			// First, parse the value
			NumberExtractor nex = new NumberExtractor(symbols);
			try {
				value = nex.extractNumber(value);
			} catch (java.lang.IllegalStateException noMatch) {
				// There is no number in this string.
				// In this case Word just inserts the non-numeric text,
				// without attempting to format the number
				throw new FieldResultIsNotANumberException("No number in " + value);
			}
		} else {
			Double n = Formula.number(value, symbols);
			if (n != null) return n;
		}
		
		try {
			return Double.parseDouble(value);
		} catch (Exception e) {
			// TODO: is it a bookmark?
			
			throw new FieldResultIsNotANumberException();				
		}
	}
	
	/**
	 * The field's {@code \*} switches alone applied to a value (a formula's, already numerically formatted): every one,
	 * left to right, each on the last one's result, as Word does; MERGEFORMAT and CHARFORMAT change nothing wherever
	 * they stand (Word round caps-w1, 2027-01-01). Before 17.3.10 the first one alone. @since 17.3.5
	 *
	 * @param symbols the ones a number in the value is written in, or null for a decimal point and grouping commas
	 * @param context told what Word shows, where that is known to be something else; or null
	 */
	static String applyGeneralSwitch(FieldInstruction model, String value, Formula.Symbols symbols, FieldContext context) {
		return applyGeneralSwitch(model, value, symbols, true, context);
	}

	/**
	 * A date field's {@code \*} switches: a number format (ARABIC, roman) is of what a {@code \@} picture writes; with no
	 * picture it changes nothing, as in Word (docx4j-core-ts's round core-ts-names-2).
	 */
	static String applyGeneralSwitchToDate(FieldInstruction model, String date, FieldContext context) {
		return applyGeneralSwitch(model, date, null, model.hasSwitch("\\@"), context);
	}

	private static String applyGeneralSwitch(FieldInstruction model, String value, Formula.Symbols symbols, boolean numberFormats,
			FieldContext context) {
		List<String> formats = findAllSwitchValues("\\*", model.getParameters());
		if (formats == null) return value;
		String result = value;
		for (String format : formats) {
			if (format == null) format = "";
			if (!numberFormats && isNumberFormat(format)) continue;
			// a number format is of the number itself, whatever came before it
			result = isNumberFormat(format) ? formatWholeNumber(format, value, symbols, context) : formatGeneral(model, format, result);
		}
		notePictureAfter(model, context);
		return result;
	}

	private static boolean hasNumberFormat(FieldInstruction model) {
		List<String> formats = findAllSwitchValues("\\*", model.getParameters());
		if (formats == null) return false;
		for (String format : formats) {
			if (isNumberFormat(format)) return true;
		}
		return false;
	}

	/**
	 * A value in a whole-number format, as Word: what its text is worth ({@link #worthOf}), rounded, a half away from
	 * zero; a text with no number is left as it is (docx4j-core-ts's Word rounds core-ts-names and core-ts-names-2).
	 * Before 17.3.10 anything but a whole number was 1.
	 *
	 * @param context told what Word shows, where that is something else (an error, or a space for zero); or null
	 */
	private static String formatWholeNumber(String format, String value, Formula.Symbols symbols, FieldContext context) {

		if (value == null) return "";
		BigDecimal number = worthOf(value, symbols == null ? Formula.Symbols.DEFAULT : symbols);
		if (number == null) {
			log.debug("No number in " + value + "; \\* " + format + " ignored");
			return value;
		}
		boolean arabic = "ARABIC".equals(format);
		BigDecimal whole = number.setScale(0, RoundingMode.HALF_UP);
		if (context != null) context.wordShows(wordShows(arabic, number, whole));
		if (whole.abs().compareTo(MAX_ARABIC) > 0) return whole.toPlainString();
		return NumberFormatter.getCurrentValueFormatted(arabic ? NumberFormat.DECIMAL
				: "Roman".equals(format) ? NumberFormat.UPPER_ROMAN : NumberFormat.LOWER_ROMAN, whole.intValueExact());
	}

	private static final BigDecimal MAX_ARABIC = BigDecimal.valueOf(Integer.MAX_VALUE), MAX_ROMAN = BigDecimal.valueOf(Short.MAX_VALUE);

	/** What Word shows for a number it doesn't write in the format, or null where it writes it (round core-ts-names). */
	private static String wordShows(boolean arabic, BigDecimal number, BigDecimal whole) {
		if (number.signum() > 0 && number.compareTo(BigDecimal.ONE) < 0 && whole.signum() > 0) return NUMBER_ERROR; // 0.5 up to 1
		if (arabic) return whole.abs().compareTo(MAX_ARABIC) > 0 ? NUMBER_ERROR : null;
		if (whole.signum() == 0) return " ";
		return whole.signum() < 0 || whole.compareTo(MAX_ROMAN) > 0 ? NUMBER_ERROR : null;
	}

	private static final String NUMBER_ERROR = "Error! Number cannot be represented in specified format.";
	private static final String PICTURE_ERROR = "Error! Picture switch must be first formatting switch.";

	/** Word gives an error where a {@code \*} is before the picture ({@code \@}, {@code \#}); docx4j applies both (Word round caps-w1). */
	private static void notePictureAfter(FieldInstruction model, FieldContext context) {
		if (context == null) return;
		int general = model.getParameters().indexOf("\\*");
		if (general < 0) return;
		if (model.getParameters().indexOf("\\@") > general || model.getParameters().indexOf("\\#") > general) context.wordShows(PICTURE_ERROR);
	}

	private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d*)?|\\.\\d+");

	/**
	 * What a text is worth to a number format, or null where it has no number in it: Word works it out as a formula
	 * (docx4j-core-ts's round core-ts-names-2, whose reading this is).  Numbers with words, spaces, commas or colons
	 * between them are added (1, 2, 3 is 6; 10:30 is 40), an operator acts (12-5 is 7; 3 * 4 is 12), a number in
	 * brackets is below zero, and 5% a twentieth.  A group separator is one before three digits alone: 1,234 is a
	 * number, 12,5 two.
	 */
	private static BigDecimal worthOf(String text, Formula.Symbols symbols) {

		StringBuilder plain = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == symbols.decimal) plain.append('.');
			else if (symbols.groups(c)) {
				if (!(i > 0 && isDigit(text, i - 1) && isDigit(text, i + 1) && isDigit(text, i + 2) && isDigit(text, i + 3)
						&& !isDigit(text, i + 4))) plain.append(' ');
			} else plain.append(c == '.' ? ' ' : c);
		}

		BigDecimal sum = BigDecimal.ZERO, term = null; // the product so far, added once no * or / goes on with it
		Matcher numbers = NUMBER.matcher(plain);
		int from = 0;
		while (numbers.find()) {
			// what is next to it, spaces apart: an operator, a bracket, a percent sign
			char before = ' ', after = ' ';
			for (int i = numbers.start() - 1; i >= from && before == ' '; i--) if (!Character.isWhitespace(plain.charAt(i))) before = plain.charAt(i);
			for (int i = numbers.end(); i < plain.length() && after == ' '; i++) if (!Character.isWhitespace(plain.charAt(i))) after = plain.charAt(i);
			from = numbers.end();
			BigDecimal number = new BigDecimal(numbers.group());
			if (after == '%') number = number.movePointLeft(2);
			if (before == '-' || before == '(' && after == ')') number = number.negate();
			if (term != null && before == '*') term = term.multiply(number, MathContext.DECIMAL128);
			else if (term != null && before == '/') {
				if (number.signum() == 0) return null; // not measured: the text is left as it is
				term = term.divide(number, MathContext.DECIMAL128);
			} else {
				if (term != null) sum = sum.add(term);
				term = number;
			}
		}
		return term == null ? null : sum.add(term);
	}

	private static boolean isDigit(String text, int at) {
		return at < text.length() && text.charAt(at) >= '0' && text.charAt(at) <= '9';
	}

	/**
	 * A numeric picture ({@code \#}) applied to a number, as Word applies it, in the document's symbols.
	 *
	 * <p>A picture of sections, {@code positive;negative[;zero]} (outside a quoted literal), is read by the number's
	 * sign: a negative number takes the second section, formatted on its magnitude (its own literals showing the sign),
	 * zero the third where there is one and otherwise the first, any other number the first; an empty section, or
	 * {@code ''}, is empty text; sections after the third are not read (Word round cr089-p9, CR-089's U18).  Before
	 * 17.3.8 docx4j read no sections: the picture was one pattern, refused at the negative's first literal.</p>
	 *
	 * <p>In a section (CR-089 phase 10, Word rounds cr089-at2 to cr089-at4, U21): the document's decimal symbol marks
	 * the point; its group separator, and U+00A0, U+202F and U+2019 wherever typed, turn grouping on (by threes, with
	 * the first one typed), before or after the point; any other character among the places is a literal at its place,
	 * counted in places from the point, written whether digits or spaces surround it.  Before the point each {@code 0}
	 * is a digit and each {@code #} with no digit a space, a group separator between two digits only (so dropped among
	 * the spaces), and a negative number's sign, where the picture has no {@code -} or {@code +} of its own, written
	 * before its first digit: {@code $#,##0.00} gives {@code $-1,234.50}, {@code $   0.00} and {@code $ 150.00}.  After
	 * the point each {@code 0} is a digit and each {@code #} a digit or, where it is a trailing zero, a space
	 * ({@code #,##0} with {@code ,} the decimal symbol gives {@code 1234567891,  0}); an {@code x} after the point is the
	 * kind of the place before it.  An odd number of {@code '} gives Word's "Error! Picture string contains unmatched
	 * quotes."  Unmeasured, and as before 17.3.8: spaces at the end of the number are not written (nor the point where
	 * nothing follows it), and the rounding is DecimalFormat's.  Before 17.3.8 the point was always {@code .}, the
	 * grouping {@code ,}, the output's symbols the run's language's, any other character among the places refused, and
	 * every place after the point the first one's kind.</p>
	 *
	 * @since 17.3.8 (the symbols)
	 */
	static String formatNumber(FieldInstruction model, String wordNumberPattern, double dub, Formula.Symbols symbols)
		throws FieldFormattingException {

		if (symbols == null) symbols = Formula.Symbols.DEFAULT;
		/* Per the spec, if no numeric-formatting-switch is present, a numeric result is formatted
		 * without leading spaces or trailing fractional zeros.
		 * If the result is negative, a leading minus sign is present.
		 * If the result is a whole number, no radix point is present. */
		if ((wordNumberPattern == null) || (wordNumberPattern.length() == 0)) {
			return Formula.format(dub, 10, (char) 0, symbols);
		}
		int quotes = 0;
		for (int i = 0; i < wordNumberPattern.length(); i++) if (wordNumberPattern.charAt(i) == '\'') quotes++;
		if (quotes % 2 != 0) return "Error! Picture string contains unmatched quotes."; // Word (round cr089-at3)

		List<String> sections = numberSections(wordNumberPattern);
		if (sections.size() > 1) {
			if (dub < 0) {
				return formatNumberSection(sections.get(1), -dub, symbols);
			} else if (dub == 0 && sections.size() > 2) {
				return formatNumberSection(sections.get(2), dub, symbols);
			}
			return formatNumberSection(sections.get(0), dub, symbols);
		}
		return formatNumberSection(wordNumberPattern, dub, symbols);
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
	private static final char SIGN_ITEM = '\uE000';

	/** One section of a numeric picture (no {@code ;}) applied to a number */
	private static String formatNumberSection(String picture, double dub, Formula.Symbols symbols) throws FieldFormattingException {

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

		// the number runs from its first place to its last, with a decimal symbol or group separator next to it
		int start = firstPlace;
		while (start > 0 && numberMark(picture.charAt(start - 1), symbols)) start--;
		int end = lastPlace;
		while (end + 1 < picture.length() && numberMark(picture.charAt(end + 1), symbols)) end++;

		StringBuilder before = new StringBuilder();
		boolean percent = literalText(picture.substring(0, start), before);
		StringBuilder after = new StringBuilder();
		percent |= literalText(picture.substring(end + 1), after);

		// the places and the literals among them, before the point and after it, in order
		List<Object> intItems = new ArrayList<Object>(); // Character: a place, '0' or '#'; String: a literal
		List<Object> fracItems = new ArrayList<Object>(); // Character: a place, '0' or '#'; String: a literal
		int intPlaces = 0;
		int fracPlaces = 0;
		boolean point = false;
		char grouping = 0;
		inLiteral = false;
		for (int i = start; i <= end; i++) {
			char ch = picture.charAt(i);
			List<Object> items = point ? fracItems : intItems;
			if (ch == '\'') {
				inLiteral = !inLiteral;
			} else if (inLiteral) {
				items.add(String.valueOf(ch));
			} else if (ch == symbols.decimal) {
				if (point) throw new FieldFormattingException("Two decimal points in " + picture);
				point = true;
			} else if (symbols.groups(ch)) {
				if (grouping == 0) grouping = ch;
			} else if (ch == 'x') {
				if (!point) throw new FieldFormattingException("TODO implement 'x' digit dropper before decimal point ");
				// the kind of the place before it (as before 17.3.8, where every place after the point took the first's)
				char kind = '#';
				for (int j = fracItems.size() - 1; j >= 0; j--) {
					if (fracItems.get(j) instanceof Character) {
						kind = (Character) fracItems.get(j);
						break;
					}
				}
				fracItems.add(kind);
				fracPlaces++;
			} else if (ch == '0' || ch == '#') {
				items.add(ch);
				if (point) fracPlaces++;
				else intPlaces++;
			} else {
				if (ch == '%') percent = true;
				items.add(String.valueOf(ch)); // a literal at its place (U21)
			}
		}

		if (intPlaces < 1) {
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

		double magnitude = Math.abs(dub);
		if (percent && javaStylePercent) magnitude = magnitude * 100;

		// the digits, rounded to the places after the point (DecimalFormat, as before 17.3.8)
		StringBuilder pattern = new StringBuilder("0");
		if (fracPlaces > 0) {
			pattern.append('.');
			for (int i = 0; i < fracPlaces; i++) pattern.append('0');
		}
		DecimalFormat formatter = new DecimalFormat(pattern.toString(), DecimalFormatSymbols.getInstance(Locale.ROOT));
		formatter.setGroupingUsed(false);
		String digits = formatter.format(magnitude);
		int sep = digits.indexOf('.');
		String intDigits = sep < 0 ? digits : digits.substring(0, sep);
		String fracDigits = sep < 0 ? "" : digits.substring(sep + 1);
		if (intDigits.equals("0")) intDigits = ""; // no digit before the point

		// before the point, built from the right: a place takes the next digit, else a 0 a zero and a # a space; a
		// literal is written at its place; the digits beyond the places go before the first place (the first item)
		StringBuilder number = new StringBuilder();
		int k = 0; // digits used
		int written = 0; // digits (and zeros) written, for the grouping
		for (int i = intItems.size() - 1; i >= 0; i--) {
			Object item = intItems.get(i);
			if (item instanceof String) {
				number.append(new StringBuilder((String) item).reverse());
			} else {
				written = appendPlace(number, (Character) item, intDigits, k++, grouping, written);
			}
		}
		while (k < intDigits.length()) {
			written = appendPlace(number, '0', intDigits, k++, grouping, written);
		}
		number.reverse();

		// after the point: each 0 a digit, each # a digit or, on a trailing zero, a space; spaces at the end left out
		StringBuilder fraction = new StringBuilder();
		int lastNonZero = -1;
		for (int i = 0; i < fracDigits.length(); i++) if (fracDigits.charAt(i) != '0') lastNonZero = i;
		int f = 0;
		for (Object item : fracItems) {
			if (item instanceof String) {
				fraction.append((String) item);
			} else {
				char kind = (Character) item;
				char digit = f < fracDigits.length() ? fracDigits.charAt(f) : '0';
				fraction.append(kind == '#' && f > lastNonZero ? ' ' : digit);
				f++;
			}
		}
		int keep = fraction.length();
		while (keep > 0 && fraction.charAt(keep - 1) == ' ') keep--;
		fraction.setLength(keep);
		if (point && (fraction.length() > 0 || fracPlaces == 0)) {
			number.append(symbols.decimal).append(fraction);
		}

		boolean negative = dub < 0;
		String text = before.toString() + number + after;
		if (negative && text.indexOf(SIGN_ITEM) < 0) {
			// the sign before the first digit (Word: $-1,234.50)
			int first = 0;
			while (first < number.length() && !Character.isDigit(number.charAt(first)) && number.charAt(first) != symbols.decimal) first++;
			if (first == number.length()) first = 0;
			number.insert(first, '-');
			text = before.toString() + number + after;
		}
		return signed(text, negative);
	}

	/** Whether the character is the decimal symbol or a group separator: part of a picture's number where it is next to a place */
	private static boolean numberMark(char ch, Formula.Symbols symbols) {
		return ch == symbols.decimal || symbols.groups(ch);
	}

	/**
	 * Appends (to a number built from the right) the place's character: its digit (the k-th from the right), else
	 * a zero for a 0 and a space for a #; the group separator before a digit after each three written.  Returns the
	 * count of digits written.
	 */
	private static int appendPlace(StringBuilder number, char kind, String digits, int k, char grouping, int written) {
		char c;
		if (k < digits.length()) {
			c = digits.charAt(digits.length() - 1 - k);
		} else if (kind == '0') {
			c = '0';
		} else {
			c = ' ';
		}
		if (c != ' ' && grouping != 0 && written > 0 && written % 3 == 0) number.append(grouping);
		number.append(c);
		return c != ' ' ? written + 1 : written;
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
		if (locale == null || locale.trim().isEmpty()) return Locale.getDefault(); // the platform's (before 17.3.8, a NullPointerException)
		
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
	

	private static boolean isNumberFormat(String format) {
		return "ARABIC".equals(format) || "Roman".equals(format) || "roman".equals(format);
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
			return caps(value);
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
		
		log.debug("Ignoring format: " + format);
		// This method does not currently handle:
		// alphabetic, arabic, cardtext, dollartext, hex, ordtext, ordinal, or roman
		// so throw unimplemented, else 
		// mimic Word by including value "Error! Unknown switch argument" 
		
		return value;
	}
	
	/**
	 * As Word's FirstCap: the first letter, whatever punctuation or space is before it; the rest is left as it is
	 * written.  An apostrophe before the letter (but not an opening quotation mark) stops it (Word round caps-w1).
	 */
	private static String firstCap(String value) {

		if (value == null) return "";
		int at = 0;
		while (at < value.length() && !isInWord(value.codePointAt(at))) at += Character.charCount(value.codePointAt(at));
		if (at == value.length()) return value;
		int end = at + Character.charCount(value.codePointAt(at));
		return value.substring(0, at) + value.substring(at, end).toUpperCase() + value.substring(end);
	}

	/**
	 * As Word's Caps: a capital on each word, and the rest of it small; but a word in capitals can be left alone (see
	 * {@link #staysAsItIs}), unless the whole text has no small letter.  A hyphen or a slash ends a word; an apostrophe
	 * doesn't (docx4j-core-ts's Word rounds core-ts-numfmt-2 and core-ts-names, and docx4j's caps-w1).
	 */
	private static String caps(String value) {

		if (value == null) return "";
		boolean allCapitals = value.equals(value.toUpperCase());
		StringBuilder sb = new StringBuilder(value.length());
		for (int i = 0; i < value.length(); ) {
			int end = i;
			while (end < value.length() && isInWord(value.codePointAt(end))) end += Character.charCount(value.codePointAt(end));
			if (end == i) { // between words
				end += Character.charCount(value.codePointAt(i));
				sb.append(value, i, end);
			} else {
				String word = value.substring(i, end);
				int letter = 0;
				while (letter < word.length() && isApostrophe(word.charAt(letter))) letter++;
				if (!allCapitals && staysAsItIs(word.substring(letter), end < value.length())) sb.append(word);
				else {
					sb.append(word, 0, letter).append(firstCap(word.substring(letter).toLowerCase()));
				}
			}
			i = end;
		}
		return sb.toString();
	}

	/**
	 * Whether Caps leaves this word as it is: a capital after its first letter has something after it which is no letter
	 * (a space, a full stop, a digit, an apostrophe), and there is no small letter before its first apostrophe.  So USA
	 * does before a full stop but not at the end of the text, where DON'T and NASA's do, and O'NEIL doesn't.  So does a
	 * capital which is the word's only letter (1990S).
	 *
	 * @param followed whether the text goes on after the word (with something which is no letter)
	 */
	private static boolean staysAsItIs(String word, boolean followed) {

		int letters = 0;
		boolean afterApostrophe = false, capitalBeforeOther = false, lastIsCapital = false;
		for (int i = 0; i < word.length(); ) {
			int c = word.codePointAt(i);
			i += Character.charCount(c);
			if (isApostrophe(c)) afterApostrophe = true;
			else if (!afterApostrophe && Character.isLowerCase(c)) return false;
			if (!isLetterOrMark(c)) continue;
			lastIsCapital = Character.isUpperCase(c);
			if (++letters > 1 && lastIsCapital
					&& (i < word.length() ? !isLetterOrMark(word.codePointAt(i)) : followed)) capitalBeforeOther = true;
		}
		return capitalBeforeOther || (letters == 1 && lastIsCapital);
	}

	/** An apostrophe isn't, though U+02BC is a letter in Unicode. */
	private static boolean isLetterOrMark(int c) {
		return !isApostrophe(c) && (Character.isLetter(c) || Character.getType(c) == Character.NON_SPACING_MARK);
	}

	private static boolean isApostrophe(int c) {
		return c == '\'' || c == '\u2019' || c == '\u02BC';
	}

	private static boolean isInWord(int c) {
		return Character.isLetterOrDigit(c) || isApostrophe(c) || Character.getType(c) == Character.NON_SPACING_MARK;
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
			Locale locale = localeforLanguageTag(lang);
			dateFormat = (SimpleDateFormat)SimpleDateFormat.getDateTimeInstance(DateFormat.DEFAULT, 0, 					
					locale);
			dateFormat.setDateFormatSymbols(wordAmPm(wordMonthAbbreviations(dateFormat.getDateFormatSymbols()), lang));
			// Word writes the Gregorian calendar and ASCII digits in every language (CR-089 round cr089-at3: a fa-IR
			// run's 2024-02-03); Java's th-TH is Buddhist, its fa digits Persian.  @since 17.3.8
			dateFormat.setCalendar(new java.util.GregorianCalendar(locale));
			java.text.NumberFormat digits = java.text.NumberFormat.getIntegerInstance(Locale.ROOT);
			digits.setGroupingUsed(false);
			digits.setParseIntegerOnly(true);
			dateFormat.setNumberFormat(digits);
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
		WindowsDateFormats.Culture windows = WindowsDateFormats.find(lang);
		if (windows != null) {
			// Windows' designators, as Word writes them (CR-089 round cr089-at3: de-DE's are empty, "3:05 "). @since 17.3.8
			symbols.setAmPmStrings(new String[] { windows.am, windows.pm });
			return symbols;
		}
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
