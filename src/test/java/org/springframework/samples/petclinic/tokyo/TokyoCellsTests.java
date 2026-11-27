package org.springframework.samples.petclinic.tokyo;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class TokyoCellsTests {

	@ParameterizedTest
	@CsvSource({ "'13,396', 13396", "' 565,562 ', 565562", "0, 0", "3632, 3632", "-457, -457", "'5)  12，730', 12730",
			"１２３, 123" })
	void readsACountFromTextWithSeparatorsAndSpaces(String cell, int count) {
		assertThat(TokyoCells.count(cell)).isEqualTo(count);
	}

	@Test
	void readsACountFromANumber() {
		assertThat(TokyoCells.count(9925)).isEqualTo(9925);
	}

	@ParameterizedTest
	@ValueSource(strings = { "…", "－", "", "(249)", "令和8年度", "3000000000", "1)" })
	void leavesACellWithoutACountEmpty(String cell) {
		assertThat(TokyoCells.count(cell)).isNull();
	}

	@Test
	void leavesAMissingCellEmpty() {
		assertThat(TokyoCells.count(null)).isNull();
		assertThat(TokyoCells.decimal(null)).isNull();
		assertThat(TokyoCells.text(null)).isNull();
		assertThat(TokyoCells.fiscalYear(null)).isNull();
	}

	@Test
	void readsADecimalFromANumberOrFromText() {
		assertThat(TokyoCells.decimal(74.2)).isEqualTo(74.2);
		assertThat(TokyoCells.decimal("68.8")).isEqualTo(68.8);
		assertThat(TokyoCells.decimal(35)).isEqualTo(35.0);
		assertThat(TokyoCells.decimal("1,136.2")).isEqualTo(1136.2);
		assertThat(TokyoCells.decimal("-0.5")).isEqualTo(-0.5);
		assertThat(TokyoCells.decimal("…")).isNull();
	}

	@ParameterizedTest
	@CsvSource({ "昭和55年度, 1980", "昭和63年度, 1988", "平成元年度, 1989", "平成 2年度, 1990", "平成31年度, 2019", "令和元年度, 2019",
			"令和 3年度, 2021", "令和4, 2022", "令和　6, 2024" })
	void readsAFiscalYearOfAJapaneseEra(String cell, int year) {
		assertThat(TokyoCells.fiscalYear(cell)).isEqualTo(year);
	}

	@Test
	void readsAFiscalYearOfTheGregorianCalendar() {
		assertThat(TokyoCells.fiscalYear(2024)).isEqualTo(2024);
		assertThat(TokyoCells.fiscalYear("2017")).isEqualTo(2017);
		assertThat(TokyoCells.fiscalYear("総数")).isNull();
	}

	@Test
	void readsTextWithoutTheSpacesAroundIt() {
		assertThat(TokyoCells.text(" 町田市保健所 ")).isEqualTo("町田市保健所");
		assertThat(TokyoCells.text("  ")).isNull();
		assertThat(TokyoCells.text(7)).isEqualTo("7");
	}

	@Test
	void takesTheSpacesOutOfColumnHeaders() {
		Map<String, Object> row = new LinkedHashMap<>();
		// the same header as two tables of the yearbook write it
		row.put("ほ乳類 Mammals／種類 Species", 93);
		row.put("ほ乳類 Mammals ／点数 Number", 1074);
		row.put("有料分（ペット）　猫", 55);

		assertThat(TokyoCells.tidy(row)).containsExactly(Map.entry("ほ乳類Mammals／種類Species", 93),
				Map.entry("ほ乳類Mammals／点数Number", 1074), Map.entry("有料分（ペット）猫", 55));
	}

	@Test
	void findsAColumnByTheEndOfItsHeader() {
		Map<String, Object> row = new LinkedHashMap<>();
		row.put("入園人員Numberofvisitors／総数Total", 3362664);
		row.put("入園人員Numberofvisitors／有料Paid／総数Total", 2299829);
		row.put("入園人員Numberofvisitors／無料Free", 1062835);

		assertThat(TokyoCells.ending(row, "visitors／総数Total")).isEqualTo(3362664);
		assertThat(TokyoCells.ending(row, "有料Paid／総数Total")).isEqualTo(2299829);
		assertThat(TokyoCells.ending(row, "無料Free")).isEqualTo(1062835);
		assertThat(TokyoCells.ending(row, "1日平均Dailyaverage")).isNull();
	}

}
