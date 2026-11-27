package org.springframework.samples.petclinic.tokyo;

import java.util.List;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.samples.petclinic.tokyo.TokyoYearbookTables.Table;
import org.springframework.samples.petclinic.upstream.MockUpstreamTests;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Queries the tables of the Tokyo Statistical Yearbook through their generated fields,
 * with the answers recorded in <code>src/main/resources/mock-upstreams</code>.
 */
class TokyoYearbookIntegrationTests extends MockUpstreamTests {

	@Autowired
	private JsonMapper mapper;

	@Test
	void wardsRankedByAColumnOfTheirTable() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("""
				{
				  tokyoHygieneBusinessesByDistrict(kind: WARD, sortBy: "publicBathsTotal", order: DESC, limit: 3) {
				    code district japaneseName kind endOfFiscalYear publicBathsTotal beautySalon
				  }
				}""")
			.execute()
			// the header 公衆浴場 Public baths／総数 Total is the field publicBathsTotal
			.path("tokyoHygieneBusinessesByDistrict[*].district")
			.entityList(String.class)
			.containsExactly("Taito-ku", "Minato-ku", "Shibuya-ku")
			.path("tokyoHygieneBusinessesByDistrict[*].publicBathsTotal")
			.entityList(Integer.class)
			.containsExactly(226, 174, 110)
			.path("tokyoHygieneBusinessesByDistrict[0].code")
			.entity(Integer.class)
			.isEqualTo(13106)
			.path("tokyoHygieneBusinessesByDistrict[0].japaneseName")
			.entity(String.class)
			.isEqualTo("台東区")
			.path("tokyoHygieneBusinessesByDistrict[0].kind")
			.entity(String.class)
			.isEqualTo("WARD")
			.path("tokyoHygieneBusinessesByDistrict[0].endOfFiscalYear")
			.entity(Integer.class)
			.isEqualTo(2024)
			.path("tokyoHygieneBusinessesByDistrict[2].beautySalon")
			.entity(Integer.class)
			.isEqualTo(3437);

		// a table of the yearbook is read as the dog registrations are: all rows at once
		this.mockUpstreams.verify(1,
				postRequestedFor(urlPathEqualTo(
						"/tokyo-open-data/api/t000003d2000001165-de8107c6d4e1b3ddad6a814d1a3571bb-0/json"))
					.withQueryParam("limit", equalTo("1000"))
					.withRequestBody(equalToJson("{}")));
	}

	@Test
	void lowestFirstWithoutAnOrder() {
		this.graphQl.document(
				"""
						{ tokyoFoodBusinessesByDistrict(kind: WARD, sortBy: "convenienceStore", limit: 1) { district convenienceStore eateries } }""")
			.execute()
			.path("tokyoFoodBusinessesByDistrict[0].district")
			.entity(String.class)
			.isEqualTo("Arakawa-ku")
			.path("tokyoFoodBusinessesByDistrict[0].convenienceStore")
			.entity(Integer.class)
			.isEqualTo(102)
			.path("tokyoFoodBusinessesByDistrict[0].eateries")
			.entity(Integer.class)
			.isEqualTo(2251);
	}

	@Test
	void oneDistrictByTheNamesAClientMayWrite() {
		this.graphQl
			.document(
					"""
							{
							  latin: tokyoMotorVehiclesByDistrict(district: "Setagaya") { district kind motorVehiclesRegisteredTotal }
							  yearbook: tokyoMotorVehiclesByDistrict(district: "setagaya-ku") { motorVehiclesRegisteredTotal }
							  japanese: tokyoMotorVehiclesByDistrict(district: "世田谷区") { motorVehiclesRegisteredTotal }
							}""")
			.execute()
			.path("latin[*].district")
			.entityList(String.class)
			.containsExactly("Setagaya-ku")
			.path("latin[0].kind")
			.entity(String.class)
			.isEqualTo("WARD")
			.path("latin[0].motorVehiclesRegisteredTotal")
			.entity(Integer.class)
			.isEqualTo(189118)
			.path("yearbook[0].motorVehiclesRegisteredTotal")
			.entity(Integer.class)
			.isEqualTo(189118)
			.path("japanese[0].motorVehiclesRegisteredTotal")
			.entity(Integer.class)
			.isEqualTo(189118);
	}

	@Test
	void sumsAreLeftOutUnlessAQueryAsksForThem() {
		this.graphQl
			.document(
					"""
							{
							  districts: tokyoFiresByDistrict { kind }
							  areas: tokyoFiresByDistrict(kind: AREA) { district year numberOfFiresTotal }
							  tokyo: tokyoHygieneBusinessesByDistrict(district: "Tokyo-to") { kind endOfFiscalYear publicBathsTotal }
							}""")
			.execute()
			// 23 wards, 26 cities, 5 towns and 8 villages
			.path("districts[*].kind")
			.entityList(String.class)
			.satisfies((kinds) -> assertThat(kinds).hasSize(62).doesNotContain("AREA"))
			.path("areas[*].district")
			.entityList(String.class)
			.satisfies((names) -> assertThat(names).startsWith("Tokyo-to", "Tokyo-to", "All ku", "All shi"))
			.path("areas[1].numberOfFiresTotal")
			.entity(Integer.class)
			.isEqualTo(4548)
			// the row of all of Tokyo comes once for each of five years
			.path("tokyo[*].endOfFiscalYear")
			.entityList(Integer.class)
			.containsExactly(2020, 2021, 2022, 2023, 2024)
			.path("tokyo[*].publicBathsTotal")
			.entityList(Integer.class)
			.containsExactly(1900, 1888, 1920, 1907, 1891)
			.path("tokyo[0].kind")
			.entity(String.class)
			.isEqualTo("AREA");
	}

	@Test
	void aNumberBehindTheMarkOfAFootnote() {
		this.graphQl.document(
				"""
						{ tokyoPublicRentalHousingByDistrict(district: "Kita-ku") { district mark urbanRenaissanceAgencyHousing } }""")
			.execute()
			// the cell holds 5) 12，730, with a full-width comma
			.path("tokyoPublicRentalHousingByDistrict[0].urbanRenaissanceAgencyHousing")
			.entity(Integer.class)
			.isEqualTo(12730)
			.path("tokyoPublicRentalHousingByDistrict[0].mark")
			.entity(String.class)
			.isEqualTo("5)");
	}

	@Test
	void aSortFieldThatTheTableDoesNotHave() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("{ tokyoFiresByDistrict(kind: WARD, sortBy: \"fires\") { district } }")
			.execute()
			.errors()
			.satisfy((errors) -> assertThat(errors).singleElement().satisfies((error) -> {
				assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
				assertThat(error.getMessage()).contains("tokyoFiresByDistrict does not have a field named fires")
					.contains("numberOfFiresTotal");
			}));

		// the field is refused before a request goes out
		this.mockUpstreams.verify(0, postRequestedFor(urlPathMatching("/tokyo-open-data/.*")));
	}

	@Test
	void aDistrictThatTokyoDoesNotHave() {
		this.graphQl.document("{ tokyoParksByDistrict(district: \"Yokohama\") { district } }")
			.execute()
			.errors()
			.satisfy((errors) -> assertThat(errors).singleElement().satisfies((error) -> {
				assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
				assertThat(error.getMessage()).contains("Tokyo does not have a municipality named Yokohama");
			}));
	}

	@Test
	void everyTableReturnsItsRowOfEachWard() {
		List<Table> tables = TokyoYearbookTables.read(this.mapper);
		assertThat(tables).hasSize(53);

		for (Table table : tables) {
			String firstColumn = table.columns().get(0).name();
			this.graphQl
				.document("{ %s(kind: WARD) { code district japaneseName kind %s } }".formatted(table.field(),
						firstColumn))
				.execute()
				.path(table.field() + "[*].code")
				.entityList(Integer.class)
				.satisfies((codes) -> assertThat(codes).as(table.field())
					.hasSize(23)
					.allSatisfy((code) -> assertThat(code).isBetween(13101, 13123))
					.doesNotHaveDuplicates())
				.path(table.field() + "[*].district")
				.entityList(String.class)
				.satisfies((names) -> assertThat(names).as(table.field())
					.allSatisfy((name) -> assertThat(name).endsWith("-ku")));
		}
	}

}
