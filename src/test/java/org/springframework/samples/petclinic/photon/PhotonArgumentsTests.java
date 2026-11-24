package org.springframework.samples.petclinic.photon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.samples.petclinic.photon.PhotonPlace.Point;
import org.springframework.samples.petclinic.upstream.InvalidArgumentException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class PhotonArgumentsTests {

	@ParameterizedTest
	@CsvSource({ "amenity:veterinary, amenity:veterinary", "' Leisure:Dog_Park ', leisure:dog_park", "tourism, tourism",
			":zoo, :zoo", "!shop:pet, !shop:pet", "amenity:!cafe, amenity:!cafe" })
	void readsATagInTheFormsPhotonFiltersBy(String written, String osmTag) {
		assertThat(PhotonArguments.tag(written)).isEqualTo(osmTag);
	}

	@ParameterizedTest
	@ValueSource(strings = { "veterinary clinic", "amenity=veterinary", "amenity:", "amenity:veterinary,shop:pet" })
	void refusesATagInAnotherForm(String written) {
		assertThatExceptionOfType(InvalidArgumentException.class).isThrownBy(() -> PhotonArguments.tag(written))
			.withMessageContaining(written)
			.withMessageContaining("key:value");
	}

	@Test
	void leavesTheTagOutWhenAQueryDoesNotGiveOne() {
		assertThat(PhotonArguments.tag(null)).isNull();
		assertThat(PhotonArguments.tag(" ")).isNull();
	}

	@ParameterizedTest
	@CsvSource({ "JP, JP", "jp, JP", "Japan, JP", "japan, JP", "France, FR" })
	void readsACountryAsItsTwoLettersOrItsEnglishName(String written, String code) {
		assertThat(PhotonArguments.countryCode(written)).isEqualTo(code);
	}

	@ParameterizedTest
	@ValueSource(strings = { "JPN", "XX", "Nippon" })
	void refusesACountryItCannotFind(String written) {
		assertThatExceptionOfType(InvalidArgumentException.class).isThrownBy(() -> PhotonArguments.countryCode(written))
			.withMessageContaining(written + " is not a country code");
	}

	@ParameterizedTest
	@CsvSource({ "en, en", "DE, de", "fr, fr", "local, default", "default, default" })
	void readsALanguageAsTheParameterOfPhoton(String written, String lang) {
		assertThat(PhotonArguments.language(written)).isEqualTo(lang);
	}

	@Test
	void asksForEnglishNamesWithoutALanguage() {
		assertThat(PhotonArguments.language(null)).isEqualTo("en");
	}

	@Test
	void namesTheLanguagesPhotonHasWhenAnotherIsAsked() {
		// Photon answers 400 to ja, and the local names of Japan are the Japanese ones
		assertThatExceptionOfType(InvalidArgumentException.class).isThrownBy(() -> PhotonArguments.language("ja"))
			.withMessageContaining("local gives the names as they are written in the country")
			.withMessageContaining("ja is not one of these four values");
	}

	@Test
	void readsAPointFromBothCoordinates() {
		assertThat(PhotonArguments.point(35.681, 139.767)).isEqualTo(new Point(35.681, 139.767));
		assertThat(PhotonArguments.point(null, null)).isNull();
	}

	@Test
	void refusesOneCoordinateWithoutTheOther() {
		assertThatExceptionOfType(InvalidArgumentException.class).isThrownBy(() -> PhotonArguments.point(35.681, null))
			.withMessageContaining("latitude and longitude go together");
	}

	@Test
	void saysThatALatitudeAbove90MayBeALongitude() {
		assertThatExceptionOfType(InvalidArgumentException.class)
			.isThrownBy(() -> PhotonArguments.point(139.767, 35.681))
			.withMessageContaining("139.767 is outside that range")
			.withMessageContaining("swapped");
		assertThatExceptionOfType(InvalidArgumentException.class).isThrownBy(() -> PhotonArguments.point(35.681, 200.0))
			.withMessageContaining("A longitude lies between -180 and 180");
	}

	@ParameterizedTest
	@CsvSource({ "2.5, 2.5", "0, 0.1", "-3, 0.1", "0.1, 0.1", "50, 50", "6000, 50" })
	void movesARadiusIntoTheRangeItServes(double asked, double radius) {
		assertThat(PhotonArguments.radius(asked)).isEqualTo(radius);
	}

}
