package org.springframework.samples.petclinic.tokyo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.samples.petclinic.tokyo.TokyoMunicipality.Kind;
import org.springframework.samples.petclinic.upstream.InvalidArgumentException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class TokyoMunicipalityTests {

	@ParameterizedTest
	@CsvSource({ "世田谷区, 世田谷区", "Setagaya-ku, 世田谷区", "setagaya, 世田谷区", "Setagaya Ward, 世田谷区", "Setagaya City, 世田谷区",
			"Hachioji-shi, 八王子市", "Hachiōji City, 八王子市", "Nishi-Tokyo, 西東京市", "Okutama Town, 奥多摩町",
			"hinohara-mura, 檜原村", "Toshima-ku, 豊島区", "Toshima City, 豊島区", "Toshima Village, 利島村", "Toshima-mura, 利島村" })
	void findsAMunicipalityByTheNamesAClientMayWrite(String written, String japaneseName) {
		assertThat(TokyoMunicipality.named(written).japaneseName()).isEqualTo(japaneseName);
	}

	@Test
	void knowsAMunicipalityByItsJapaneseNameAndLeavesTheSumsOut() {
		assertThat(TokyoMunicipality.known("渋谷区").name()).isEqualTo("Shibuya-ku");
		// the yearbook writes the village with a small ヶ
		assertThat(TokyoMunicipality.known("青ヶ島村").name()).isEqualTo("Aogashima-mura");
		// 区部 is the sum of the wards, and 東京都 all of Tokyo
		assertThat(TokyoMunicipality.known("区部")).isNull();
		assertThat(TokyoMunicipality.known("東京都")).isNull();
		assertThat(TokyoMunicipality.known(null)).isNull();
	}

	@Test
	void asksWhichOfTwoMunicipalitiesWithOneNameIsMeant() {
		assertThatExceptionOfType(InvalidArgumentException.class).isThrownBy(() -> TokyoMunicipality.named("Toshima"))
			.withMessageContaining("Toshima-ku and Toshima-mura");
	}

	@Test
	void refusesANameThatTokyoDoesNotHave() {
		assertThatExceptionOfType(InvalidArgumentException.class).isThrownBy(() -> TokyoMunicipality.named("Osaka"))
			.withMessageContaining("Tokyo does not have a municipality named Osaka");
		// Setagaya is a ward, so the suffix of a village does not match it
		assertThatExceptionOfType(InvalidArgumentException.class)
			.isThrownBy(() -> TokyoMunicipality.named("Setagaya-mura"));
	}

	@Test
	void keepsTheJapaneseNameOfAMunicipalityThatIsNewToTheTable() {
		assertThat(TokyoMunicipality.ofJapaneseName("新しい町"))
			.isEqualTo(new TokyoMunicipality("新しい町", "新しい町", Kind.TOWN));
		assertThat(TokyoMunicipality.ofJapaneseName("渋谷区"))
			.isEqualTo(new TokyoMunicipality("Shibuya-ku", "渋谷区", Kind.WARD));
	}

}
