package org.springframework.samples.petclinic.tokyo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Answers the queries on the zoos of the Tokyo Metropolitan Government from the tables of
 * the Tokyo Statistical Yearbook: the animals of two zoos by class, and the visitors of
 * four zoos by fiscal year.
 * <p>
 * The yearbook prints its headers in Japanese and in English, and a header with several
 * levels becomes a path, such as <code>入園人員 Number of visitors／有料 Paid／総数 Total</code>.
 * The first part of a path differs in its spacing from table to table, so a column is
 * found by the end of its header.
 */
@Controller
class TokyoZoosGraphQLController {

	// the header of a class of animals, such as ほ乳類Mammals／種類Species
	private static final Pattern SPECIES_COLUMN = Pattern.compile("(.+?)([A-Z][A-Za-z]*)／種類Species");

	private static final String ALL_CLASSES = "Total";

	// the row of a whole fiscal year in the table of months
	private static final String WHOLE_YEAR = "総数";

	private final TokyoTables tables;

	TokyoZoosGraphQLController(TokyoTables tables) {
		this.tables = tables;
	}

	@QueryMapping
	List<Animals> tokyoZooAnimals(@Argument Zoo zoo) {
		List<Animals> animals = new ArrayList<>();
		for (Zoo counted : zoos(zoo)) {
			if (counted.animals != null) {
				this.tables.rows(counted.animals).forEach((row) -> {
					Integer fiscalYear = TokyoCells.fiscalYear(row.get("Endoffiscalyear"));
					if (fiscalYear != null) {
						animals.add(Animals.of(counted, fiscalYear, row));
					}
				});
			}
		}
		animals.sort(Comparator.comparing(Animals::zoo).thenComparingInt(Animals::fiscalYear));
		return animals;
	}

	@QueryMapping
	List<Visitors> tokyoZooVisitors(@Argument Zoo zoo) {
		List<Visitors> visitors = new ArrayList<>();
		for (Zoo visited : zoos(zoo)) {
			for (Map<String, Object> row : this.tables.rows(visited.visitors)) {
				Integer fiscalYear = TokyoCells.fiscalYear(row.get("Fiscalyear"));
				// the table of Ueno Zoo also holds a row for each month
				boolean wholeYear = !row.containsKey("月次") || WHOLE_YEAR.equals(TokyoCells.text(row.get("月次")));
				if (fiscalYear != null && wholeYear) {
					visitors.add(Visitors.of(visited, fiscalYear, VisitorCounts.of(row)));
				}
			}
		}
		visitors.sort(Comparator.comparing(Visitors::zoo).thenComparingInt(Visitors::fiscalYear));
		return visitors;
	}

	@QueryMapping
	List<MonthlyVisitors> uenoZooMonthlyVisitors() {
		List<MonthlyVisitors> months = new ArrayList<>();
		for (Map<String, Object> row : this.tables.rows(Zoo.UENO.visitors)) {
			Integer fiscalYear = TokyoCells.fiscalYear(row.get("Fiscalyear"));
			Integer month = TokyoCells.count(row.get("月次"));
			if (fiscalYear != null && month != null && month >= 1 && month <= 12) {
				// a fiscal year runs from April to March, so January to March fall in
				// the next calendar year
				int year = (month >= 4) ? fiscalYear : fiscalYear + 1;
				months.add(MonthlyVisitors.of(fiscalYear, year, month, VisitorCounts.of(row)));
			}
		}
		months.sort(Comparator.comparingInt(MonthlyVisitors::year).thenComparingInt(MonthlyVisitors::month));
		return months;
	}

	private static List<Zoo> zoos(Zoo zoo) {
		return (zoo != null) ? List.of(zoo) : Arrays.asList(Zoo.values());
	}

	/**
	 * The four zoos in the yearbook. The yearbook counts the animals of the first two.
	 */
	enum Zoo {

		UENO("Ueno Zoological Gardens", "恩賜上野動物園", TokyoTable.UENO_ZOO_ANIMALS, TokyoTable.UENO_ZOO_VISITORS),

		TAMA("Tama Zoological Park", "多摩動物公園", TokyoTable.TAMA_ZOO_ANIMALS, TokyoTable.TAMA_ZOO_VISITORS),

		INOKASHIRA("Inokashira Park Zoo", "井の頭自然文化園", null, TokyoTable.INOKASHIRA_ZOO_VISITORS),

		KASAI("Tokyo Sea Life Park", "葛西臨海水族園", null, TokyoTable.KASAI_AQUARIUM_VISITORS);

		private final String englishName;

		private final String japaneseName;

		private final TokyoTable animals;

		private final TokyoTable visitors;

		Zoo(String englishName, String japaneseName, TokyoTable animals, TokyoTable visitors) {
			this.englishName = englishName;
			this.japaneseName = japaneseName;
			this.animals = animals;
			this.visitors = visitors;
		}

	}

	/**
	 * The animals of one zoo at the end of a fiscal year.
	 */
	record Animals(Zoo zoo, String name, String japaneseName, int fiscalYear, Integer species, Integer animals,
			List<AnimalClass> classes) {

		static Animals of(Zoo zoo, int fiscalYear, Map<String, Object> row) {
			Integer species = null;
			Integer animals = null;
			List<AnimalClass> classes = new ArrayList<>();
			for (Map.Entry<String, Object> cell : row.entrySet()) {
				Matcher header = SPECIES_COLUMN.matcher(cell.getKey());
				if (!header.matches()) {
					continue;
				}
				// the number of animals is the column next to the number of species
				Integer number = TokyoCells.count(row.get(header.group(1) + header.group(2) + "／点数Number"));
				if (header.group(2).equals(ALL_CLASSES)) {
					species = TokyoCells.count(cell.getValue());
					animals = number;
				}
				else {
					classes.add(new AnimalClass(header.group(2), header.group(1), TokyoCells.count(cell.getValue()),
							number));
				}
			}
			return new Animals(zoo, zoo.englishName, zoo.japaneseName, fiscalYear, species, animals, classes);
		}

	}

	/**
	 * One class of animals, under the English and the Japanese name of the yearbook.
	 */
	record AnimalClass(String name, String japaneseName, Integer species, Integer animals) {

	}

	/**
	 * The visitors of one zoo in a fiscal year.
	 */
	record Visitors(Zoo zoo, String name, String japaneseName, int fiscalYear, Integer openDays, Integer visitors,
			Integer paidVisitors, Integer paidAdults, Integer paidJuniorHighStudents, Integer paidGroupAdults,
			Integer paidGroupJuniorHighStudents, Integer freeVisitors, Integer dailyAverage) {

		static Visitors of(Zoo zoo, int fiscalYear, VisitorCounts counts) {
			return new Visitors(zoo, zoo.englishName, zoo.japaneseName, fiscalYear, counts.openDays(),
					counts.visitors(), counts.paidVisitors(), counts.paidAdults(), counts.paidJuniorHighStudents(),
					counts.paidGroupAdults(), counts.paidGroupJuniorHighStudents(), counts.freeVisitors(),
					counts.dailyAverage());
		}

	}

	/**
	 * The visitors of Ueno Zoo in one month.
	 */
	record MonthlyVisitors(int fiscalYear, int year, int month, Integer openDays, Integer visitors,
			Integer paidVisitors, Integer paidAdults, Integer paidJuniorHighStudents, Integer paidGroupAdults,
			Integer paidGroupJuniorHighStudents, Integer freeVisitors, Integer dailyAverage) {

		static MonthlyVisitors of(int fiscalYear, int year, int month, VisitorCounts counts) {
			return new MonthlyVisitors(fiscalYear, year, month, counts.openDays(), counts.visitors(),
					counts.paidVisitors(), counts.paidAdults(), counts.paidJuniorHighStudents(),
					counts.paidGroupAdults(), counts.paidGroupJuniorHighStudents(), counts.freeVisitors(),
					counts.dailyAverage());
		}

	}

	/**
	 * The columns that the tables of visitors share.
	 */
	record VisitorCounts(Integer openDays, Integer visitors, Integer paidVisitors, Integer paidAdults,
			Integer paidJuniorHighStudents, Integer paidGroupAdults, Integer paidGroupJuniorHighStudents,
			Integer freeVisitors, Integer dailyAverage) {

		static VisitorCounts of(Map<String, Object> row) {
			return new VisitorCounts(TokyoCells.count(TokyoCells.ending(row, "Numberofopendays")),
					TokyoCells.count(TokyoCells.ending(row, "visitors／総数Total")),
					TokyoCells.count(TokyoCells.ending(row, "有料Paid／総数Total")),
					TokyoCells.count(TokyoCells.ending(row, "普通General／大人Adults")),
					TokyoCells.count(TokyoCells.ending(row, "普通General／中学生Juniorhighschoolstudents")),
					TokyoCells.count(TokyoCells.ending(row, "団体Group／大人Adults")),
					TokyoCells.count(TokyoCells.ending(row, "団体Group／中学生Juniorhighschoolstudents")),
					TokyoCells.count(TokyoCells.ending(row, "無料Free")),
					TokyoCells.count(TokyoCells.ending(row, "1日平均Dailyaverage")));
		}

	}

}
