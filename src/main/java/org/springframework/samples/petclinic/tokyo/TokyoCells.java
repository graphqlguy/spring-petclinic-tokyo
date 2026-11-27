package org.springframework.samples.petclinic.tokyo;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the cells of the tables in the Tokyo open data catalogue. The tables started as
 * spreadsheets, and the API returns their cells as it found them: a count is a number in
 * one table and the text <code>13,396</code> in another, a missing value is
 * <code>…</code>, and a fiscal year is <code>2022</code>, <code>4</code> or
 * <code>令和 3年度</code>.
 */
final class TokyoCells {

	// a year in the Japanese calendar, such as 昭和55年度, 平成元年度, 令和 3年度 or 令和4
	private static final Pattern ERA_YEAR = Pattern.compile("(昭和|平成|令和)[\\s\\u3000]*(元|\\d+)");

	// the year before the first year of each era: Showa 1 is 1926, Heisei 1 is 1989 and
	// Reiwa 1 is 2019
	private static final Map<String, Integer> BEFORE_ERA = Map.of("昭和", 1925, "平成", 1988, "令和", 2018);

	private static final Pattern WHITESPACE = Pattern.compile("[\\s\\u3000]+");

	// the mark of a footnote in front of a number, as in 5)12，730
	private static final Pattern FOOTNOTE_MARK = Pattern.compile("^\\d\\)");

	private TokyoCells() {
	}

	/**
	 * Returns a row whose column headers are without whitespace. The same header comes
	 * with different spacing from table to table, such as <code>ほ乳類 Mammals／種類
	 * Species</code> and <code>ほ乳類 Mammals ／種類 Species</code>.
	 */
	static Map<String, Object> tidy(Map<String, Object> row) {
		Map<String, Object> tidy = new LinkedHashMap<>();
		row.forEach((header, cell) -> tidy.put(WHITESPACE.matcher(header).replaceAll(""), cell));
		return tidy;
	}

	/**
	 * A count, from a number or from text with thousands separators and spaces around it.
	 * The comma can be the full-width one, and the mark of a footnote can stand in front
	 * of the number.
	 * @return the count, or null for a cell that does not hold one
	 */
	static Integer count(Object cell) {
		if (cell instanceof Number number) {
			return number.intValue();
		}
		if (cell instanceof String text) {
			String digits = digits(text);
			// 18 digits fit a long, and a count above the range of Int is left empty
			if (digits.matches("-?\\d{1,18}")) {
				long count = Long.parseLong(digits);
				return (count >= Integer.MIN_VALUE && count <= Integer.MAX_VALUE) ? Integer.valueOf((int) count) : null;
			}
		}
		return null;
	}

	/**
	 * A number with decimals, such as a percentage.
	 * @return the number, or null for a cell that does not hold one
	 */
	static Double decimal(Object cell) {
		if (cell instanceof Number number) {
			return number.doubleValue();
		}
		if (cell instanceof String text) {
			String digits = digits(text);
			if (digits.matches("-?\\d+(\\.\\d+)?")) {
				return Double.valueOf(digits);
			}
		}
		return null;
	}

	// the text of a number without spaces, separators and the mark of a footnote
	private static String digits(String text) {
		String plain = WHITESPACE.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC)).replaceAll("");
		return FOOTNOTE_MARK.matcher(plain).replaceFirst("").replace(",", "");
	}

	/**
	 * The text of a cell without the spaces around it.
	 * @return the text, or null for an empty cell
	 */
	static String text(Object cell) {
		if (cell == null) {
			return null;
		}
		String text = cell.toString().strip();
		return text.isEmpty() ? null : text;
	}

	/**
	 * The year in which a fiscal year starts, from a year of the Gregorian calendar or
	 * from a year of a Japanese era.
	 * @return the year, or null for a cell that does not hold one
	 */
	static Integer fiscalYear(Object cell) {
		if (cell instanceof Number number) {
			return number.intValue();
		}
		if (cell instanceof String text) {
			Matcher era = ERA_YEAR.matcher(text);
			if (era.find()) {
				// 元 is the first year of an era
				int year = era.group(2).equals("元") ? 1 : Integer.parseInt(era.group(2));
				return BEFORE_ERA.get(era.group(1)) + year;
			}
			return count(text);
		}
		return null;
	}

	/**
	 * The cell of the first column whose header ends with the given text. The headers of
	 * the yearbook tables are paths such as <code>入園人員Numberofvisitors／無料Free</code>, and
	 * their first part differs between tables.
	 */
	static Object ending(Map<String, Object> row, String headerEnd) {
		for (Map.Entry<String, Object> cell : row.entrySet()) {
			if (cell.getKey().endsWith(headerEnd)) {
				return cell.getValue();
			}
		}
		return null;
	}

}
