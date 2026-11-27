package org.springframework.samples.petclinic.upstream;

import org.junit.jupiter.api.Test;
import org.springframework.graphql.execution.ErrorType;

import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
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

}
