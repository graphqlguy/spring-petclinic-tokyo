package org.springframework.samples.petclinic.upstream;

import org.junit.jupiter.api.Test;
import org.springframework.graphql.execution.ErrorType;

import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingXPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Queries the public services through GraphQL, with the answers recorded in
 * <code>src/main/resources/mock-upstreams</code>.
 */
class MockUpstreamIntegrationTests extends MockUpstreamTests {

	@Test
	void mostRegisteredDogsOfTokyoFromItsOpenData() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("""
				{
				  tokyoDogRegistrations(sort: { field: REGISTERED_DOGS, order: DESC }, size: 3) {
				    totalRegistrations
				    totalPages
				    registrations {
				      municipality japaneseName kind fiscalYear registeredDogs rabiesVaccinations vaccinationRate
				    }
				  }
				}""")
			.execute()
			.path("tokyoDogRegistrations.totalRegistrations")
			.entity(Integer.class)
			.isEqualTo(62)
			.path("tokyoDogRegistrations.totalPages")
			.entity(Integer.class)
			.isEqualTo(21)
			.path("tokyoDogRegistrations.registrations[*].municipality")
			.entityList(String.class)
			.containsExactly("Setagaya-ku", "Ota-ku", "Adachi-ku")
			.path("tokyoDogRegistrations.registrations[0].japaneseName")
			.entity(String.class)
			.isEqualTo("世田谷区")
			.path("tokyoDogRegistrations.registrations[0].kind")
			.entity(String.class)
			.isEqualTo("WARD")
			// without a fiscal year the newest one answers, and R4 is the fourth year of
			// Reiwa
			.path("tokyoDogRegistrations.registrations[0].fiscalYear")
			.entity(Integer.class)
			.isEqualTo(2022)
			.path("tokyoDogRegistrations.registrations[0].registeredDogs")
			.entity(Integer.class)
			.isEqualTo(42475)
			.path("tokyoDogRegistrations.registrations[0].rabiesVaccinations")
			.entity(Integer.class)
			.isEqualTo(30560)
			.path("tokyoDogRegistrations.registrations[0].vaccinationRate")
			.entity(Double.class)
			.isEqualTo(71.9);

		// the service reads with POST, and the body {} asks for every row and column
		this.mockUpstreams.verify(1,
				postRequestedFor(urlPathEqualTo(
						"/tokyo-open-data/api/t000055d0000000429-16c06103a1686717b0ca88f0bf92ae38-0/json"))
					.withQueryParam("limit", equalTo("1000"))
					.withHeader("Content-Type", containing("application/json"))
					.withRequestBody(equalToJson("{}")));
	}

	@Test
	void dogsOfOneTokyoWardInAYearOfTheHeiseiEra() {
		this.graphQl.document("""
				{
				  latin: tokyoDogRegistrations(fiscalYear: 2004, municipality: "shibuya") {
				    registrations { municipality fiscalYear registeredDogs rabiesVaccinations }
				  }
				  japanese: tokyoDogRegistrations(fiscalYear: 2004, municipality: "渋谷区") {
				    totalRegistrations
				    registrations { municipality registeredDogs }
				  }
				}""")
			.execute()
			.path("latin.registrations[0].municipality")
			.entity(String.class)
			.isEqualTo("Shibuya-ku")
			// the column 16登録頭数 is the sixteenth year of Heisei
			.path("latin.registrations[0].fiscalYear")
			.entity(Integer.class)
			.isEqualTo(2004)
			.path("latin.registrations[0].registeredDogs")
			.entity(Integer.class)
			.isEqualTo(6118)
			.path("latin.registrations[0].rabiesVaccinations")
			.entity(Integer.class)
			.isEqualTo(4227)
			.path("japanese.totalRegistrations")
			.entity(Integer.class)
			.isEqualTo(1)
			.path("japanese.registrations[0].registeredDogs")
			.entity(Integer.class)
			.isEqualTo(6118);
	}

	@Test
	void tokyoWardWithTheLowestVaccinationRate() {
		this.graphQl.document("""
				{
				  tokyoDogRegistrations(kind: WARD, sort: { field: VACCINATION_RATE }, size: 1) {
				    totalRegistrations
				    registrations { municipality vaccinationRate }
				  }
				}""")
			.execute()
			.path("tokyoDogRegistrations.totalRegistrations")
			.entity(Integer.class)
			.isEqualTo(23)
			.path("tokyoDogRegistrations.registrations[0].municipality")
			.entity(String.class)
			.isEqualTo("Chiyoda-ku")
			.path("tokyoDogRegistrations.registrations[0].vaccinationRate")
			.entity(Double.class)
			.isEqualTo(44.5);
	}

	@Test
	void dogsOfOneTokyoWardInEveryYear() {
		this.graphQl.document("""
				{ tokyoDogRegistrationHistory(municipality: "Shibuya City") { fiscalYear registeredDogs } }""")
			.execute()
			.path("tokyoDogRegistrationHistory[*].fiscalYear")
			.entityList(Integer.class)
			.satisfies((years) -> assertThat(years).hasSize(19).startsWith(2004, 2005).endsWith(2021, 2022))
			.path("tokyoDogRegistrationHistory[18].registeredDogs")
			.entity(Integer.class)
			.isEqualTo(11370);
	}

	@Test
	void dogsOfAllOfTokyoAddedUp() {
		this.graphQl.document("""
				{
				  tokyo: tokyoDogRegistrationTotals {
				    fiscalYear municipalities registeredDogs rabiesVaccinations vaccinationRate
				  }
				  wards: tokyoDogRegistrationTotals(kind: WARD) { fiscalYear municipalities registeredDogs }
				}""")
			.execute()
			.path("tokyo[0].fiscalYear")
			.entity(Integer.class)
			.isEqualTo(2004)
			.path("tokyo[0].registeredDogs")
			.entity(Integer.class)
			.isEqualTo(393333)
			.path("tokyo[18].fiscalYear")
			.entity(Integer.class)
			.isEqualTo(2022)
			.path("tokyo[18].municipalities")
			.entity(Integer.class)
			.isEqualTo(62)
			.path("tokyo[18].registeredDogs")
			.entity(Integer.class)
			.isEqualTo(543727)
			.path("tokyo[18].rabiesVaccinations")
			.entity(Integer.class)
			.isEqualTo(379907)
			.path("tokyo[18].vaccinationRate")
			.entity(Double.class)
			.isEqualTo(69.9)
			.path("wards[18].municipalities")
			.entity(Integer.class)
			.isEqualTo(23)
			.path("wards[18].registeredDogs")
			.entity(Integer.class)
			.isEqualTo(354687);
	}

	@Test
	void tokyoAsksWhichToshimaIsMeant() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("{ tokyoDogRegistrationHistory(municipality: \"Toshima\") { fiscalYear } }")
			.execute()
			.errors()
			.satisfy((errors) -> assertThat(errors).singleElement().satisfies((error) -> {
				assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
				assertThat(error.getMessage()).contains("Toshima-ku and Toshima-mura");
			}));

		// the name is refused before a request goes out
		this.mockUpstreams.verify(0, postRequestedFor(urlPathMatching("/tokyo-open-data/.*")));
	}

	@Test
	void tokyoNamesTheFiscalYearsItHas() {
		this.graphQl.document("{ tokyoDogRegistrations(fiscalYear: 1999) { totalRegistrations } }")
			.execute()
			.errors()
			.satisfy((errors) -> assertThat(errors).singleElement().satisfies((error) -> {
				assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
				assertThat(error.getMessage()).contains("2004 to 2022");
			}));
	}

	@Test
	void veterinaryClinicsAroundAPointFromPhoton() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("""
				{
				  photonNearby(latitude: 35.6584716, longitude: 139.700401, tag: "amenity:veterinary", radiusKm: 1.2) {
				    name tag layer street locality district city countryCode latitude longitude distanceMeters osmUrl
				  }
				}""")
			.execute()
			// the recording holds the 16 clinics within 3 km, and 3 of them are within
			// 1.2
			// km. A clinic without an English name in OpenStreetMap keeps its Japanese
			// one.
			.path("photonNearby[*].name")
			.entityList(String.class)
			.containsExactly("Friends Animal Hospital", "代官山動物病院", "ペッツファースト動物病院　代官山高度医療センター")
			.path("photonNearby[*].distanceMeters")
			.entityList(Integer.class)
			.containsExactly(436, 998, 1158)
			.path("photonNearby[0].tag")
			.entity(String.class)
			.isEqualTo("amenity:veterinary")
			.path("photonNearby[0].layer")
			.entity(String.class)
			.isEqualTo("house")
			.path("photonNearby[0].street")
			.entity(String.class)
			.isEqualTo("Meiji-dori Avenue")
			.path("photonNearby[0].district")
			.entity(String.class)
			.isEqualTo("Shibuya")
			.path("photonNearby[0].countryCode")
			.entity(String.class)
			.isEqualTo("JP")
			// GeoJSON holds the longitude first
			.path("photonNearby[0].latitude")
			.entity(Double.class)
			.isEqualTo(35.6568957)
			.path("photonNearby[0].longitude")
			.entity(Double.class)
			.isEqualTo(139.7048178)
			.path("photonNearby[0].osmUrl")
			.entity(String.class)
			.isEqualTo("https://www.openstreetmap.org/node/1378123982");

		// the places around a point come from /reverse, with the radius in kilometres
		this.mockUpstreams.verify(1,
				getRequestedFor(urlPathEqualTo("/photon/reverse")).withQueryParam("lat", equalTo("35.6584716"))
					.withQueryParam("lon", equalTo("139.700401"))
					.withQueryParam("radius", equalTo("1.2"))
					.withQueryParam("osm_tag", equalTo("amenity:veterinary"))
					.withQueryParam("lang", equalTo("en"))
					.withQueryParam("limit", equalTo("10")));
	}

	@Test
	void dogParksAroundAPlaceFoundByNameFromPhoton() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("""
				{
				  photonSearch(query: "Shibuya Station", countryCode: "Japan", limit: 1) {
				    name tag latitude longitude distanceMeters
				    nearby(tag: "leisure:dog_park", radiusKm: 2, language: "local") { name district distanceMeters }
				  }
				}""")
			.execute()
			.path("photonSearch[*].name")
			.entityList(String.class)
			.containsExactly("Shibuya Station")
			.path("photonSearch[0].tag")
			.entity(String.class)
			.isEqualTo("highway:bus_stop")
			// the search did not name a point to measure from
			.path("photonSearch[0].distanceMeters")
			.valueIsNull()
			.path("photonSearch[0].nearby[*].name")
			.entityList(String.class)
			.containsExactly("Dog Garden", "Green dog", "代々木公園ドッグラン")
			.path("photonSearch[0].nearby[*].district")
			.entityList(String.class)
			.containsExactly("渋谷区", "渋谷区", "渋谷区")
			.path("photonSearch[0].nearby[*].distanceMeters")
			.entityList(Integer.class)
			.containsExactly(998, 1002, 1704);

		// one request finds the place, and the country goes out as its two letters
		this.mockUpstreams.verify(1,
				getRequestedFor(urlPathEqualTo("/photon/api")).withQueryParam("q", equalTo("Shibuya Station"))
					.withQueryParam("countrycode", equalTo("JP"))
					.withQueryParam("lang", equalTo("en"))
					.withQueryParam("limit", equalTo("1")));
		// a second one asks around the point of that place. local is default for Photon,
		// and the limit has room for the place itself.
		this.mockUpstreams.verify(1,
				getRequestedFor(urlPathEqualTo("/photon/reverse")).withQueryParam("lat", equalTo("35.6584716"))
					.withQueryParam("lon", equalTo("139.700401"))
					.withQueryParam("radius", equalTo("2.0"))
					.withQueryParam("osm_tag", equalTo("leisure:dog_park"))
					.withQueryParam("lang", equalTo("default"))
					.withQueryParam("limit", equalTo("11")));
	}

	@Test
	void photonLeavesAPlaceOutOfItsOwnSurroundings() {
		this.graphQl.document(
				"""
						{ photonSearch(query: "Shibuya Station", limit: 1) { name nearby(radiusKm: 0.5) { name distanceMeters } } }""")
			.execute()
			// the recording of the nearest places starts with the station itself, at 0 m
			.path("photonSearch[0].nearby[*].name")
			.entityList(String.class)
			.containsExactly("しぶにしデッキ", "Jingu-dori Street", "Shibuya Deck")
			.path("photonSearch[0].nearby[*].distanceMeters")
			.entityList(Integer.class)
			.containsExactly(9, 9, 19);
	}

	@Test
	void photonAsksAroundFivePlacesOfOneQuery() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("""
				{ photonSearch(query: "Shibuya Station", limit: 6) { name nearby(tag: "shop:pet") { name } } }""")
			.execute()
			.errors()
			.satisfy((errors) -> assertThat(errors).singleElement().satisfies((error) -> {
				assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
				assertThat(error.getMessage()).contains("One query can select nearby on 5 places");
				assertThat(error.getPath()).isEqualTo("photonSearch[5].nearby");
			}))
			// the first five places keep their answers
			.path("photonSearch[0].nearby[0].name")
			.entity(String.class)
			.isEqualTo("ベビードール")
			.path("photonSearch[5].nearby")
			.valueIsNull();

		this.mockUpstreams.verify(5, getRequestedFor(urlPathEqualTo("/photon/reverse")));
	}

	@Test
	void photonSaysThatALatitudeAbove90MayBeALongitude() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("{ photonNearby(latitude: 139.7004, longitude: 35.6585) { name } }")
			.execute()
			.errors()
			.satisfy((errors) -> assertThat(errors).singleElement().satisfies((error) -> {
				assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
				assertThat(error.getMessage()).contains("139.7004 is outside that range").contains("swapped");
			}));

		// the point is refused before a request goes out
		this.mockUpstreams.verify(0, getRequestedFor(urlPathMatching("/photon/.*")));
	}

	@Test
	void photonNamesTheLanguagesItHas() {
		this.graphQl.document("{ photonSearch(query: \"Shibuya Station\", language: \"ja\") { name } }")
			.execute()
			.errors()
			.satisfy((errors) -> assertThat(errors).singleElement().satisfies((error) -> {
				assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
				assertThat(error.getMessage()).contains("local gives the names as they are written in the country");
			}));
	}

	@Test
	void photonAnswersATagWithoutPlacesWithAnEmptyList() {
		this.graphQl.document(
				"""
						{ photonNearby(latitude: 35.6584716, longitude: 139.700401, tag: "amenity:unicorn_stable") { name } }""")
			.execute()
			.path("photonNearby")
			.entityList(Object.class)
			.hasSize(0);
	}

	@Test
	void dogOccurrencesInBelgiumFromGbif() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("""
				{
				  gbifSearchOccurrences(taxonKey: [6164210], country: [BE], page: 1, size: 2) {
				    count
				    results { key scientificName countryCode eventDate }
				  }
				}""")
			.execute()
			.path("gbifSearchOccurrences.count")
			.entity(Long.class)
			.isEqualTo(3749L)
			.path("gbifSearchOccurrences.results[0].scientificName")
			.entity(String.class)
			.isEqualTo("Canis familiaris Linnaeus, 1758")
			.path("gbifSearchOccurrences.results[0].countryCode")
			.entity(String.class)
			.isEqualTo("BE");

		// pages count from 0, so page 1 with 2 on a page starts at GBIF's offset 2
		this.mockUpstreams.verify(getRequestedFor(urlPathEqualTo("/gbif/v1/occurrence/search"))
			.withQueryParam("taxonKey", equalTo("6164210"))
			.withQueryParam("country", equalTo("BE"))
			.withQueryParam("offset", equalTo("2"))
			.withQueryParam("limit", equalTo("2")));
	}

	@Test
	void dogInTheGbifBackboneWithCountsByKingdom() {
		this.graphQl.document("""
				{
				  gbifNameUsage(usageKey: 6164210) { scientificName rank family }
				  gbifDatasetMetrics(key: "d7dddbf4-2cf0-4f39-9b2a-bb099caae36c") { countByKingdom { key value } }
				}""")
			.execute()
			.path("gbifNameUsage.scientificName")
			.entity(String.class)
			.isEqualTo("Canis lupus familiaris Linnaeus, 1758")
			.path("gbifNameUsage.rank")
			.entity(String.class)
			.isEqualTo("SUBSPECIES")
			// GBIF answers with a map of counts, and the schema has a list of entries
			.path("gbifDatasetMetrics.countByKingdom[0].key")
			.entity(String.class)
			.isEqualTo("ANIMALIA")
			.path("gbifDatasetMetrics.countByKingdom[0].value")
			.entity(Integer.class)
			.isEqualTo(2909803);
	}

	@Test
	void gbifAnswerWithoutContentBecomesNull() {
		this.graphQl.document("""
				{ gbifInstitutionMasterSourceMetadata(key: "6f7571ff-9943-4dee-9707-48743806493e") { source } }""")
			.execute()
			.path("gbifInstitutionMasterSourceMetadata")
			.valueIsNull();
	}

	@Test
	void adverseEventsOfDogsFromOpenFda() {
		this.mockUpstreams.resetRequests();
		String search = "animal.species:\"Dog\" AND original_receive_date:[20260101 TO 20261231]";

		this.graphQl.document("""
				query($search: String) {
				  openfdaAnimalAndVeterinaryEvents(search: $search, sort: "original_receive_date:desc", limit: 3) {
				    meta { last_updated results { skip limit total } }
				    results {
				      unique_aer_id_number original_receive_date serious_ae
				      animal { species gender age { min unit } breed { is_crossbred } }
				      drug { brand_name route active_ingredients { name dose { numerator numerator_unit } } }
				      reaction { veddra_term_name }
				      outcome { medical_status }
				    }
				  }
				}""")
			.variable("search", search)
			.execute()
			.path("openfdaAnimalAndVeterinaryEvents.meta.results.total")
			.entity(Integer.class)
			.isEqualTo(26143)
			.path("openfdaAnimalAndVeterinaryEvents.results[*].unique_aer_id_number")
			.entityList(String.class)
			.containsExactly("USA-USFDACVM-2026-US-035565", "USA-USFDACVM-2026-US-035646",
					"USA-USFDACVM-2026-US-035558")
			.path("openfdaAnimalAndVeterinaryEvents.results[0].animal.species")
			.entity(String.class)
			.isEqualTo("Dog")
			// openFDA sends every value of a report as text, dates as YYYYMMDD
			.path("openfdaAnimalAndVeterinaryEvents.results[0].original_receive_date")
			.entity(String.class)
			.isEqualTo("20260626")
			.path("openfdaAnimalAndVeterinaryEvents.results[2].reaction[0].veddra_term_name")
			.entity(String.class)
			.isEqualTo("Vomiting");

		this.mockUpstreams.verify(getRequestedFor(urlPathEqualTo("/openfda/animalandveterinary/event.json"))
			.withQueryParam("search", equalTo(search))
			.withQueryParam("sort", equalTo("original_receive_date:desc"))
			.withQueryParam("limit", equalTo("3"))
			.withoutQueryParam("skip")
			.withoutQueryParam("count"));
	}

	@Test
	void mostReportedReactionsOfDogsFromOpenFda() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("""
				{
				  openfdaAnimalAndVeterinaryEventCounts(search: "animal.species:Dog",
				      count: "reaction.veddra_term_name.exact", limit: 5) {
				    results { term count }
				  }
				}""")
			.execute()
			.path("openfdaAnimalAndVeterinaryEventCounts.results[0].term")
			.entity(String.class)
			.isEqualTo("Vomiting")
			.path("openfdaAnimalAndVeterinaryEventCounts.results[0].count")
			.entity(Integer.class)
			.isEqualTo(196274);

		this.mockUpstreams.verify(getRequestedFor(urlPathEqualTo("/openfda/animalandveterinary/event.json"))
			.withQueryParam("search", equalTo("animal.species:Dog"))
			.withQueryParam("count", equalTo("reaction.veddra_term_name.exact"))
			.withQueryParam("limit", equalTo("5")));
	}

	@Test
	void openFdaCountsByDateAnswerATime() {
		this.graphQl.document("""
				{ openfdaAnimalAndVeterinaryEventCounts(count: "original_receive_date") { results { time count } } }""")
			.execute()
			.path("openfdaAnimalAndVeterinaryEventCounts.results[0].time")
			.entity(String.class)
			.isEqualTo("20260601")
			.path("openfdaAnimalAndVeterinaryEventCounts.results[0].count")
			.entity(Integer.class)
			.isEqualTo(53);
	}

	@Test
	void openFdaSearchWithoutMatchesBecomesNull() {
		this.graphQl.document("""
				{ openfdaAnimalAndVeterinaryEvents(search: "animal.species:Zzz") { results { report_id } } }""")
			.execute()
			.path("openfdaAnimalAndVeterinaryEvents")
			.valueIsNull();
	}

	@Test
	void openFdaRejectsALimitAboveOneThousand() {
		this.graphQl.document("{ openfdaAnimalAndVeterinaryEvents(limit: 2000) { results { report_id } } }")
			.execute()
			.errors()
			.satisfy((errors) -> assertThat(errors).singleElement().satisfies((error) -> {
				assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
				assertThat(error.getMessage()).contains("Limit cannot exceed 1000 results for search requests");
			}));
	}

	@Test
	void mammalsSeenInTokyoFromInaturalist() {
		this.mockUpstreams.resetRequests();

		this.graphQl
			.document(
					"""
							{
							  inaturalistObservationSpeciesCounts(place_id: "10935", iconic_taxa: "Mammalia", year: "2026", per_page: 5) {
							    total_results page per_page
							    results {
							      count
							      taxon {
							        id name rank preferred_common_name iconic_taxon_name observations_count wikipedia_url
							        preferred_establishment_means
							        establishment_means { establishment_means place { id display_name } }
							      }
							    }
							  }
							}""")
			.execute()
			.path("inaturalistObservationSpeciesCounts.total_results")
			.entity(Integer.class)
			.isEqualTo(51)
			.path("inaturalistObservationSpeciesCounts.results[*].taxon.preferred_common_name")
			.entityList(String.class)
			.containsExactly("Japanese Raccoon Dog", "Common Raccoon", "Red Fox", "Masked Palm Civet", "Domestic Cat")
			.path("inaturalistObservationSpeciesCounts.results[0].count")
			.entity(Integer.class)
			.isEqualTo(399)
			// the raccoon dog is native, and iNaturalist names the place for a species
			// that
			// people brought to Tokyo, such as the common raccoon
			.path("inaturalistObservationSpeciesCounts.results[1].taxon.preferred_establishment_means")
			.entity(String.class)
			.isEqualTo("introduced")
			.path("inaturalistObservationSpeciesCounts.results[1].taxon.establishment_means.place.display_name")
			.entity(String.class)
			.isEqualTo("Tokyo, JP");

		// the arguments go to iNaturalist as query parameters of the same name
		this.mockUpstreams.verify(getRequestedFor(urlPathEqualTo("/inaturalist/v1/observations/species_counts"))
			.withQueryParam("place_id", equalTo("10935"))
			.withQueryParam("iconic_taxa", equalTo("Mammalia"))
			.withQueryParam("year", equalTo("2026"))
			.withQueryParam("per_page", equalTo("5"))
			.withoutQueryParam("taxon_id")
			.withoutQueryParam("d1"));
	}

	@Test
	void tokyoAsAPlaceFromInaturalist() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("""
				{
				  inaturalistPlaceAutocomplete(q: "Tokyo", per_page: 3) {
				    total_results
				    results { id name display_name admin_level location ancestor_place_ids }
				  }
				  inaturalistPlaceDetails(id: "10935") { results { id slug display_name } }
				}""")
			.execute()
			.path("inaturalistPlaceAutocomplete.results[0].id")
			.entity(Integer.class)
			.isEqualTo(10935)
			.path("inaturalistPlaceAutocomplete.results[0].display_name")
			.entity(String.class)
			.isEqualTo("Tokyo, JP")
			.path("inaturalistPlaceDetails.results[0].slug")
			.entity(String.class)
			.isEqualTo("tokyo");

		this.mockUpstreams.verify(getRequestedFor(urlPathEqualTo("/inaturalist/v1/places/autocomplete"))
			.withQueryParam("q", equalTo("Tokyo"))
			.withQueryParam("per_page", equalTo("3")));
		this.mockUpstreams.verify(getRequestedFor(urlPathEqualTo("/inaturalist/v1/places/10935")));
	}

	@Test
	void taxaByNameFromInaturalist() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("""
				{
				  inaturalistTaxonSearch(q: "dog", rank: "species", per_page: 3) {
				    total_results
				    results { id name rank rank_level preferred_common_name matched_term is_active extinct }
				  }
				  inaturalistTaxonAutocomplete(q: "hedgehog", per_page: 3) { results { id name preferred_common_name } }
				}""")
			.execute()
			.path("inaturalistTaxonSearch.total_results")
			.entity(Integer.class)
			.isEqualTo(689)
			.path("inaturalistTaxonSearch.results[2].name")
			.entity(String.class)
			.isEqualTo("Canis familiaris")
			.path("inaturalistTaxonSearch.results[2].preferred_common_name")
			.entity(String.class)
			.isEqualTo("Domestic Dog")
			.path("inaturalistTaxonAutocomplete.results[0].name")
			.entity(String.class)
			.isEqualTo("Erinaceus europaeus");

		this.mockUpstreams
			.verify(getRequestedFor(urlPathEqualTo("/inaturalist/v1/taxa")).withQueryParam("q", equalTo("dog"))
				.withQueryParam("rank", equalTo("species"))
				.withQueryParam("per_page", equalTo("3")));
	}

	@Test
	void oneTaxonWithItsAncestorsFromInaturalist() {
		this.graphQl.document("""
				{
				  inaturalistTaxonDetails(id: "47144") {
				    results {
				      id name preferred_common_name wikipedia_summary
				      default_photo { url medium_url license_code attribution }
				      ancestors { rank name }
				      children { name preferred_common_name }
				    }
				  }
				}""")
			.execute()
			.path("inaturalistTaxonDetails.results[0].name")
			.entity(String.class)
			.isEqualTo("Canis familiaris")
			.path("inaturalistTaxonDetails.results[0].ancestors[*].name")
			.entityList(String.class)
			.contains("Carnivora", "Canidae", "Canis")
			.path("inaturalistTaxonDetails.results[0].children[*].name")
			.entityList(String.class)
			.hasSize(2);
	}

	@Test
	void veterinaryPapersFromEuropePmcOverSoap() {
		this.mockUpstreams.resetRequests();

		this.graphQl
			.document(
					"""
							{
							  europePmcSearchPublications(queryString: "canine parvovirus vaccine", resultType: "lite", pageSize: 3) {
							    version hitCount nextCursorMark
							    request { queryString resultType cursorMark pageSize }
							    resultList {
							      result {
							        id source pmid pmcid doi title authorString journalTitle pubYear isOpenAccess citedByCount
							        firstPublicationDate fullTextIdList { fullTextId }
							      }
							    }
							  }
							}""")
			.execute()
			.path("europePmcSearchPublications.hitCount")
			.entity(Integer.class)
			.isEqualTo(2734)
			.path("europePmcSearchPublications.request.resultType")
			.entity(String.class)
			.isEqualTo("LITE")
			.path("europePmcSearchPublications.resultList.result[*].id")
			.entityList(String.class)
			.hasSize(3)
			.path("europePmcSearchPublications.resultList.result[1].title")
			.entity(String.class)
			.satisfies((title) -> assertThat(title).startsWith("Development of a Novel Canine Parvovirus Vaccine"))
			.path("europePmcSearchPublications.resultList.result[0].journalTitle")
			.entity(String.class)
			.isEqualTo("Vaccines (Basel)")
			.path("europePmcSearchPublications.resultList.result[0].citedByCount")
			.entity(Integer.class)
			.isEqualTo(2)
			.path("europePmcSearchPublications.resultList.result[0].fullTextIdList.fullTextId")
			.entityList(String.class)
			.containsExactly("PMC12390283");

		// the arguments go out as the elements of the SOAP request, under their own names
		this.mockUpstreams.verify(postRequestedFor(urlPathEqualTo("/europepmc/europepmc/webservices/soap"))
			.withRequestBody(matchingXPath("//*[local-name()='searchPublications']"
					+ "[queryString='canine parvovirus vaccine'][resultType='lite'][cursorMark='*'][pageSize='3']"
					+ "[not(sort)][not(synonym)]")));
	}

	@Test
	void papersThatCiteAPaperFromEuropePmcOverSoap() {
		this.graphQl.document("""
				{
				  europePmcGetCitations(id: "37766175", source: "MED", offSet: 0, pageSize: 3) {
				    hitCount
				    request { id source offSet pageSize }
				    citationList { citation { id source citationType title authorString journalAbbreviation pubYear } }
				  }
				}""")
			.execute()
			.path("europePmcGetCitations.hitCount")
			.entity(Integer.class)
			.isEqualTo(14)
			.path("europePmcGetCitations.citationList.citation[*].id")
			.entityList(String.class)
			.hasSize(3)
			.path("europePmcGetCitations.citationList.citation[0].journalAbbreviation")
			.entity(String.class)
			.isEqualTo("Vet Anim Sci");
	}

	@Test
	void europePmcPaperWithoutCitationsHasAnEmptyList() {
		this.graphQl.document("""
				{ europePmcGetCitations(id: "0", source: "MED") { hitCount citationList { citation { id } } } }""")
			.execute()
			.path("europePmcGetCitations.hitCount")
			.entity(Integer.class)
			.isEqualTo(0)
			.path("europePmcGetCitations.citationList.citation")
			.valueIsNull();
	}

	@Test
	void referencesOfAPaperFromEuropePmcOverSoap() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("""
				{
				  europePmcGetReferences(id: "37766175", source: "MED", pageSize: 3) {
				    hitCount
				    referenceList { reference { id title journalAbbreviation pubYear ISSN citedOrder match } }
				  }
				}""")
			.execute()
			.path("europePmcGetReferences.hitCount")
			.entity(Integer.class)
			.isEqualTo(26)
			.path("europePmcGetReferences.referenceList.reference[0].citedOrder")
			.entity(Integer.class)
			.isEqualTo(1)
			.path("europePmcGetReferences.referenceList.reference[0].journalAbbreviation")
			.entity(String.class)
			.isEqualTo("Vet Microbiol");

		this.mockUpstreams.verify(
				postRequestedFor(urlPathEqualTo("/europepmc/europepmc/webservices/soap")).withRequestBody(matchingXPath(
						"//*[local-name()='getReferences'][id='37766175'][source='MED'][pageSize='3'][not(offSet)]")));
	}

	@Test
	void europePmcSoapFaultReachesTheClient() {
		this.graphQl.document("{ europePmcSearchPublications(queryString: \"\") { hitCount } }")
			.execute()
			.errors()
			.satisfy((errors) -> assertThat(errors).singleElement().satisfies((error) -> {
				assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
				assertThat(error.getMessage()).contains("No search criteria provided");
			}));
	}

}
