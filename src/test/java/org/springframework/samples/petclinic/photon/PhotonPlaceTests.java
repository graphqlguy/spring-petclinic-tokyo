package org.springframework.samples.petclinic.photon;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import org.springframework.samples.petclinic.photon.PhotonApi.Feature;
import org.springframework.samples.petclinic.photon.PhotonApi.Geometry;
import org.springframework.samples.petclinic.photon.PhotonPlace.Point;

import static org.assertj.core.api.Assertions.assertThat;

class PhotonPlaceTests {

	private static final Point SHIBUYA_STATION = new Point(35.6584716, 139.700401);

	// a feature of the answer recorded for the veterinary clinics around Shibuya Station
	private static final Feature CLINIC = new Feature(
			Map.ofEntries(Map.entry("osm_type", "N"), Map.entry("osm_id", 1378123982L), Map.entry("osm_key", "amenity"),
					Map.entry("osm_value", "veterinary"), Map.entry("type", "house"),
					Map.entry("name", "Friends Animal Hospital"), Map.entry("street", "Meiji-dori Avenue"),
					Map.entry("locality", "Shibuya 3"), Map.entry("district", "Shibuya"), Map.entry("city", "Tokyo"),
					Map.entry("country", "Japan"), Map.entry("postcode", "150-0002"), Map.entry("countrycode", "JP")),
			new Geometry(List.of(139.7048178, 35.6568957)));

	@Test
	void readsTheLongitudeBeforeTheLatitudeAsGeoJsonOrdersThem() {
		PhotonPlace place = PhotonPlace.of(CLINIC, null);

		assertThat(place.latitude()).isEqualTo(35.6568957);
		assertThat(place.longitude()).isEqualTo(139.7048178);
	}

	@Test
	void givesThePropertiesOfPhotonTheNamesOfTheSchema() {
		PhotonPlace place = PhotonPlace.of(CLINIC, null);

		assertThat(place.name()).isEqualTo("Friends Animal Hospital");
		assertThat(place.tag()).isEqualTo("amenity:veterinary");
		assertThat(place.layer()).isEqualTo("house");
		assertThat(place.street()).isEqualTo("Meiji-dori Avenue");
		assertThat(place.locality()).isEqualTo("Shibuya 3");
		assertThat(place.district()).isEqualTo("Shibuya");
		assertThat(place.city()).isEqualTo("Tokyo");
		assertThat(place.countryCode()).isEqualTo("JP");
		assertThat(place.postcode()).isEqualTo("150-0002");
		assertThat(place.osmUrl()).isEqualTo("https://www.openstreetmap.org/node/1378123982");
		// the feature does not have these properties
		assertThat(place.houseNumber()).isNull();
		assertThat(place.state()).isNull();
	}

	@Test
	void measuresTheDistanceFromThePointOfTheQuery() {
		assertThat(PhotonPlace.of(CLINIC, SHIBUYA_STATION).distanceMeters()).isEqualTo(436);
		assertThat(PhotonPlace.of(CLINIC, null).distanceMeters()).isNull();
	}

	@Test
	void measuresAKnownDistance() {
		// Tokyo Station to Shibuya Station is 6.5 km in a straight line
		Point tokyoStation = new Point(35.681236, 139.767125);

		assertThat(tokyoStation.metersTo(SHIBUYA_STATION)).isBetween(6400, 6600);
		assertThat(tokyoStation.metersTo(tokyoStation)).isZero();
	}

	@Test
	void linksAWayAndARelationToTheirPages() {
		assertThat(PhotonPlace.of(feature("W", 680802488L), null).osmUrl())
			.isEqualTo("https://www.openstreetmap.org/way/680802488");
		assertThat(PhotonPlace.of(feature("R", 1759477L), null).osmUrl())
			.isEqualTo("https://www.openstreetmap.org/relation/1759477");
	}

	@Test
	void skipsAFeatureWithoutAPoint() {
		assertThat(PhotonPlace.of(new Feature(Map.of("name", "Somewhere"), null), null)).isNull();
		assertThat(PhotonPlace.of(new Feature(Map.of("name", "Somewhere"), new Geometry(List.of())), null)).isNull();
	}

	private static Feature feature(String osmType, long osmId) {
		return new Feature(Map.of("osm_type", osmType, "osm_id", osmId), new Geometry(List.of(139.7, 35.66)));
	}

}
