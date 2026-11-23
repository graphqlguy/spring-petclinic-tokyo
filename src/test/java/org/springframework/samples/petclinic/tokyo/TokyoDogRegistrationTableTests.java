package org.springframework.samples.petclinic.tokyo;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import org.springframework.samples.petclinic.tokyo.TokyoMunicipality.Kind;

import static org.assertj.core.api.Assertions.assertThat;

class TokyoDogRegistrationTableTests {

	@Test
	void readsOneRegistrationForEachYearOfARow() {
		Map<String, Object> row = new LinkedHashMap<>();
		row.put("row", 13);
		row.put("地区", "渋谷区");
		// the newest year comes first here, and the reader still sorts the years
		row.put("R4登録頭数", 11370);
		row.put("R4予防注射頭数", 6780);
		row.put("30登録頭数", 9274);
		row.put("30予防注射頭数", 6577);
		row.put("16登録頭数", 6118);
		row.put("16予防注射頭数", 4227);

		assertThat(TokyoDogRegistrationTable.read(List.of(row))).containsExactly(
				new TokyoDogRegistration("Shibuya-ku", "渋谷区", Kind.WARD, 2004, 6118, 4227),
				new TokyoDogRegistration("Shibuya-ku", "渋谷区", Kind.WARD, 2018, 9274, 6577),
				new TokyoDogRegistration("Shibuya-ku", "渋谷区", Kind.WARD, 2022, 11370, 6780));
	}

	@Test
	void leavesACellWithoutANumberEmpty() {
		Map<String, Object> row = Map.of("地区", "青ケ島村", "R1登録頭数", "-", "R1予防注射頭数", 3);

		assertThat(TokyoDogRegistrationTable.read(List.of(row)))
			.containsExactly(new TokyoDogRegistration("Aogashima-mura", "青ケ島村", Kind.VILLAGE, 2019, null, 3));
		assertThat(TokyoDogRegistrationTable.read(List.of(row)).get(0).vaccinationRate()).isNull();
	}

	@Test
	void skipsARowWithoutAMunicipalityAndColumnsItDoesNotKnow() {
		assertThat(TokyoDogRegistrationTable.read(List.of(Map.of("row", 1, "R4登録頭数", 5)))).isEmpty();
		assertThat(TokyoDogRegistrationTable.read(List.of(Map.of("地区", "港区", "備考", "x")))).isEmpty();
	}

}
