package org.springframework.samples.petclinic.tokyo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the rows of the dataset "dog registrations and rabies vaccinations by
 * municipality" into one {@link TokyoDogRegistration} for each municipality and fiscal
 * year.
 * <p>
 * The dataset is a spreadsheet with a row for each municipality. Its first column, 地区,
 * names the municipality, and every fiscal year has two more: 登録頭数, the registered dogs,
 * and 予防注射頭数, the dogs vaccinated against rabies. A column header starts with the year in
 * the Japanese calendar: 16 to 30 are the years of the Heisei era, 2004 to 2018, and R1
 * to R4 are the years of the Reiwa era, 2019 to 2022. A column for a later year is read
 * the same way once the dataset has one.
 */
final class TokyoDogRegistrationTable {

	private static final String MUNICIPALITY = "地区";

	private static final String REGISTERED = "登録頭数";

	private static final String VACCINATED = "予防注射頭数";

	private static final Pattern YEAR_COLUMN = Pattern.compile("(R?)(\\d+)(" + REGISTERED + "|" + VACCINATED + ")");

	// Heisei 1 is 1989, and Reiwa 1 is 2019
	private static final int BEFORE_HEISEI = 1988;

	private static final int BEFORE_REIWA = 2018;

	private TokyoDogRegistrationTable() {
	}

	/**
	 * Reads the rows in the order of the dataset, and the years of each row from the
	 * oldest to the newest.
	 */
	static List<TokyoDogRegistration> read(List<Map<String, Object>> rows) {
		List<TokyoDogRegistration> registrations = new ArrayList<>();
		for (Map<String, Object> row : rows) {
			if (!(row.get(MUNICIPALITY) instanceof String japaneseName)) {
				continue;
			}
			TokyoMunicipality municipality = TokyoMunicipality.ofJapaneseName(japaneseName.strip());
			Map<Integer, Integer[]> years = new TreeMap<>();
			row.forEach((column, value) -> {
				Matcher header = YEAR_COLUMN.matcher(column);
				if (header.matches()) {
					int year = Integer.parseInt(header.group(2))
							+ (header.group(1).isEmpty() ? BEFORE_HEISEI : BEFORE_REIWA);
					Integer[] counts = years.computeIfAbsent(year, (key) -> new Integer[2]);
					counts[header.group(3).equals(REGISTERED) ? 0 : 1] = count(value);
				}
			});
			years.forEach((year, counts) -> registrations.add(new TokyoDogRegistration(municipality.name(),
					municipality.japaneseName(), municipality.kind(), year, counts[0], counts[1])));
		}
		return registrations;
	}

	// a cell that does not hold a number stays empty
	private static Integer count(Object value) {
		return (value instanceof Number number) ? Integer.valueOf(number.intValue()) : null;
	}

}
