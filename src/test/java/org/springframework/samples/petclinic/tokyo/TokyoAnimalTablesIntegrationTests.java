package org.springframework.samples.petclinic.tokyo;

import org.junit.jupiter.api.Test;

import org.springframework.graphql.execution.ErrorType;
import org.springframework.samples.petclinic.upstream.MockUpstreamTests;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Queries the tables of the Tokyo open data catalogue about animals through GraphQL, with
 * the answers recorded in <code>src/main/resources/mock-upstreams</code>.
 */
class TokyoAnimalTablesIntegrationTests extends MockUpstreamTests {

	@Test
	void animalsTheCentreTookInFromTextWithSeparatorsAndEraYears() {
		this.mockUpstreams.resetRequests();

		this.graphQl
			.document(
					"""
							{
							  first: tokyoAnimalCentreIntake(toFiscalYear: 1980) {
							    fiscalYear japaneseFiscalYear adultDogs puppies adultCats kittens otherAnimals total
							  }
							  heisei: tokyoAnimalCentreIntake(fromFiscalYear: 1989, toFiscalYear: 1990) { fiscalYear japaneseFiscalYear }
							  newest: tokyoAnimalCentreIntake(fromFiscalYear: 2021) { fiscalYear japaneseFiscalYear total }
							  all: tokyoAnimalCentreIntake { fiscalYear }
							}""")
			.execute()
			// the table writes 13,396 and 昭和55年度
			.path("first[0].fiscalYear")
			.entity(Integer.class)
			.isEqualTo(1980)
			.path("first[0].japaneseFiscalYear")
			.entity(String.class)
			.isEqualTo("昭和55年度")
			.path("first[0].adultDogs")
			.entity(Integer.class)
			.isEqualTo(13396)
			.path("first[0].puppies")
			.entity(Integer.class)
			.isEqualTo(9683)
			.path("first[0].adultCats")
			.entity(Integer.class)
			.isEqualTo(4979)
			.path("first[0].kittens")
			.entity(Integer.class)
			.isEqualTo(34745)
			.path("first[0].otherAnimals")
			.entity(Integer.class)
			.isEqualTo(12)
			.path("first[0].total")
			.entity(Integer.class)
			.isEqualTo(62815)
			// 平成元年度 is the first year of Heisei
			.path("heisei[*].fiscalYear")
			.entityList(Integer.class)
			.containsExactly(1989, 1990)
			.path("heisei[*].japaneseFiscalYear")
			.entityList(String.class)
			.containsExactly("平成元年度", "平成 2年度")
			.path("newest[0].japaneseFiscalYear")
			.entity(String.class)
			.isEqualTo("令和 3年度")
			.path("newest[0].total")
			.entity(Integer.class)
			.isEqualTo(421)
			.path("all[*].fiscalYear")
			.entityList(Integer.class)
			.satisfies((years) -> assertThat(years).hasSize(42).startsWith(1980).endsWith(2021));

		// each field reads its whole table, as the dog registrations do
		this.mockUpstreams.verify(4,
				postRequestedFor(urlPathEqualTo(
						"/tokyo-open-data/api/t000055d0000000427-d6f06bfad25c3a28dfe0dd34e592f46e-0/json"))
					.withQueryParam("limit", equalTo("1000"))
					.withRequestBody(equalToJson("{}")));
	}

	@Test
	void animalWelfarePromotersWithTheSumOfTheTableApart() {
		this.graphQl.document("""
				{
				  all: tokyoAnimalWelfarePromoters { totalOfTokyo municipalities { municipality } }
				  one: tokyoAnimalWelfarePromoters(municipality: "杉並区") {
				    totalOfTokyo municipalities { municipality japaneseName kind promoters }
				  }
				  villages: tokyoAnimalWelfarePromoters(kind: VILLAGE) { municipalities { promoters } }
				}""")
			.execute()
			.path("all.totalOfTokyo")
			.entity(Integer.class)
			.isEqualTo(287)
			// the row 合計 is the sum, and the list holds the 62 municipalities
			.path("all.municipalities[*].municipality")
			.entityList(String.class)
			.satisfies((names) -> assertThat(names).hasSize(62).startsWith("Chiyoda-ku").endsWith("Ogasawara-mura"))
			.path("one.totalOfTokyo")
			.entity(Integer.class)
			.isEqualTo(287)
			.path("one.municipalities[*].municipality")
			.entityList(String.class)
			.containsExactly("Suginami-ku")
			.path("one.municipalities[0].kind")
			.entity(String.class)
			.isEqualTo("WARD")
			.path("one.municipalities[0].promoters")
			.entity(Integer.class)
			.isEqualTo(15)
			.path("villages.municipalities[*].promoters")
			.entityList(Integer.class)
			.containsExactly(0, 0, 0, 0, 0, 0, 0, 0);
	}

	@Test
	void promotersOfAMunicipalityThatTokyoDoesNotHave() {
		this.mockUpstreams.resetRequests();

		this.graphQl.document("{ tokyoAnimalWelfarePromoters(municipality: \"Yokohama\") { totalOfTokyo } }")
			.execute()
			.errors()
			.satisfy((errors) -> assertThat(errors).singleElement().satisfies((error) -> {
				assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
				assertThat(error.getMessage()).contains("Tokyo does not have a municipality named Yokohama");
			}));

		this.mockUpstreams.verify(0, postRequestedFor(urlPathMatching("/tokyo-open-data/.*")));
	}

	@Test
	void officesToCallAboutALostPet() {
		this.graphQl.document("{ tokyoLostPetContacts { area japaneseArea office japaneseOffice phone } }")
			.execute()
			.path("tokyoLostPetContacts[*].area")
			.entityList(String.class)
			.containsExactly("The 23 special wards", "The Tama area", "Hachioji City", "Machida City")
			.path("tokyoLostPetContacts[*].japaneseArea")
			.entityList(String.class)
			.containsExactly("23区", "多摩地域", "八王子市内", "町田市内")
			.path("tokyoLostPetContacts[1].office")
			.entity(String.class)
			.isEqualTo("Animal Care and Consultation Center, Tama Branch")
			.path("tokyoLostPetContacts[1].japaneseOffice")
			.entity(String.class)
			.isEqualTo("動物愛護相談センター多摩支所")
			.path("tokyoLostPetContacts[1].phone")
			.entity(String.class)
			.isEqualTo("042-581-7435");
	}

	@Test
	void animalHospitalsOfMachidaOnceForBothLists() {
		this.graphQl
			.document(
					"""
							{
							  all: machidaAnimalHospitals(size: 2) {
							    totalHospitals totalPages page
							    hospitals { name postcode address phone latitude longitude services }
							  }
							  tags: machidaAnimalHospitals(service: VACCINATION_TAG_AND_DOG_LICENCE, size: 1) { totalHospitals }
							  subsidies: machidaAnimalHospitals(service: MICROCHIP_AND_NEUTERING_SUBSIDY, size: 1) { totalHospitals }
							  onTheSecondListAlone: machidaAnimalHospitals(search: "ももの木") { hospitals { name services } }
							  lastPage: machidaAnimalHospitals(page: 8) { hospitals { name } }
							}""")
			.execute()
			// 84 hospitals on the first list, 51 on the second, and 50 on both
			.path("all.totalHospitals")
			.entity(Integer.class)
			.isEqualTo(85)
			.path("all.totalPages")
			.entity(Integer.class)
			.isEqualTo(43)
			.path("all.hospitals[*].name")
			.entityList(String.class)
			.containsExactly("香西獣医科病院", "アミカル動物病院")
			.path("all.hospitals[0].postcode")
			.entity(String.class)
			.isEqualTo("194-0001")
			.path("all.hospitals[0].address")
			.entity(String.class)
			.isEqualTo("町田市つくし野3－3－59")
			.path("all.hospitals[0].phone")
			.entity(String.class)
			.isEqualTo("042-795-5935")
			.path("all.hospitals[0].latitude")
			.entity(Double.class)
			.isEqualTo(35.524179333333336)
			.path("all.hospitals[0].longitude")
			.entity(Double.class)
			.isEqualTo(139.4795618611111)
			.path("all.hospitals[0].services")
			.entityList(String.class)
			.containsExactly("VACCINATION_TAG_AND_DOG_LICENCE", "MICROCHIP_AND_NEUTERING_SUBSIDY")
			.path("tags.totalHospitals")
			.entity(Integer.class)
			.isEqualTo(84)
			.path("subsidies.totalHospitals")
			.entity(Integer.class)
			.isEqualTo(51)
			.path("onTheSecondListAlone.hospitals[0].services")
			.entityList(String.class)
			.containsExactly("MICROCHIP_AND_NEUTERING_SUBSIDY")
			// the hospital of the second list alone comes after the 84 of the first
			.path("lastPage.hospitals[*].name")
			.entityList(String.class)
			.satisfies((names) -> assertThat(names).hasSize(5).endsWith("ももの木ペットクリニック"));
	}

	@Test
	void animalHospitalsWhoseCoordinatesTheListSwapped() {
		this.graphQl.document(
				"""
						{ machidaAnimalHospitals(search: "八王子") { totalHospitals hospitals { name address latitude longitude } } }""")
			.execute()
			.path("machidaAnimalHospitals.totalHospitals")
			.entity(Integer.class)
			.isEqualTo(5)
			.path("machidaAnimalHospitals.hospitals[0].name")
			.entity(String.class)
			.isEqualTo("ドクターオザワ動物病院八王子病院")
			// the row holds 35.681568 in the column 経度 and 139.362122 in the column 緯度
			.path("machidaAnimalHospitals.hospitals[0].latitude")
			.entity(Double.class)
			.isEqualTo(35.681568)
			.path("machidaAnimalHospitals.hospitals[0].longitude")
			.entity(Double.class)
			.isEqualTo(139.362122)
			.path("machidaAnimalHospitals.hospitals[*].latitude")
			.entityList(Double.class)
			.satisfies((latitudes) -> assertThat(latitudes)
				.allSatisfy((latitude) -> assertThat(latitude).isBetween(35.0, 36.0)));
	}

	@Test
	void dogsOfFuchuWithTheSecondVaccinationRoundUntil1984() {
		this.graphQl.document("""
				{
				  rounds: fuchuDogRegistrations(fromFiscalYear: 1984, toFiscalYear: 1989) {
				    fiscalYear vaccinationTagsFirstRound vaccinationTagsSecondRound
				  }
				  newest: fuchuDogRegistrations(fromFiscalYear: 2024) {
				    fiscalYear registeredDogs vaccinationTagsFirstRound vaccinationTagsSecondRound deathNotices
				  }
				  all: fuchuDogRegistrations { fiscalYear }
				}""")
			.execute()
			.path("rounds[*].fiscalYear")
			.entityList(Integer.class)
			.containsExactly(1984, 1985, 1986, 1987, 1988, 1989)
			.path("rounds[0].vaccinationTagsSecondRound")
			.entity(Integer.class)
			.isEqualTo(3805)
			// the column holds the text 0 for 1985 to 1988
			.path("rounds[1].vaccinationTagsSecondRound")
			.entity(Integer.class)
			.isEqualTo(0)
			.path("rounds[4].vaccinationTagsSecondRound")
			.entity(Integer.class)
			.isEqualTo(0)
			// and … from 1989 on
			.path("rounds[5].vaccinationTagsSecondRound")
			.valueIsNull()
			.path("newest[0].registeredDogs")
			.entity(Integer.class)
			.isEqualTo(9925)
			.path("newest[0].vaccinationTagsFirstRound")
			.entity(Integer.class)
			.isEqualTo(7436)
			.path("newest[0].vaccinationTagsSecondRound")
			.valueIsNull()
			.path("newest[0].deathNotices")
			.entity(Integer.class)
			.isEqualTo(663)
			.path("all[*].fiscalYear")
			.entityList(Integer.class)
			.satisfies((years) -> assertThat(years).hasSize(52).startsWith(1973).endsWith(2024));
	}

	@Test
	void dogBitesOfFuchuByTheDogThatBit() {
		this.graphQl.document("""
				{
				  fuchuDogBites(fromFiscalYear: 2022) {
				    fiscalYear total byRegisteredVaccinatedDogs byRegisteredUnvaccinatedDogs
				    byUnregisteredVaccinatedDogs byUnregisteredUnvaccinatedDogs byUnknownDogs tethered notTethered
				  }
				}""")
			.execute()
			.path("fuchuDogBites[*].fiscalYear")
			.entityList(Integer.class)
			.containsExactly(2022, 2023)
			.path("fuchuDogBites[1].total")
			.entity(Integer.class)
			.isEqualTo(12)
			.path("fuchuDogBites[1].byRegisteredVaccinatedDogs")
			.entity(Integer.class)
			.isEqualTo(10)
			.path("fuchuDogBites[1].byRegisteredUnvaccinatedDogs")
			.entity(Integer.class)
			.isEqualTo(1)
			.path("fuchuDogBites[1].byUnregisteredVaccinatedDogs")
			.entity(Integer.class)
			.isEqualTo(0)
			.path("fuchuDogBites[1].byUnregisteredUnvaccinatedDogs")
			.entity(Integer.class)
			.isEqualTo(0)
			.path("fuchuDogBites[1].byUnknownDogs")
			.entity(Integer.class)
			.isEqualTo(1)
			// in 2023 the two columns about the tether add up to 14
			.path("fuchuDogBites[1].tethered")
			.entity(Integer.class)
			.isEqualTo(6)
			.path("fuchuDogBites[1].notTethered")
			.entity(Integer.class)
			.isEqualTo(8);
	}

	@Test
	void dogsAndDeadAnimalsOfTaitoByTheYearOfTheGregorianCalendar() {
		this.graphQl.document("""
				{
				  dogs: taitoDogRegistrations(fromFiscalYear: 2019, toFiscalYear: 2019) {
				    fiscalYear registeredDogs vaccinationTags reissuedVaccinationTags
				  }
				  years: taitoDogRegistrations { fiscalYear }
				  carcasses: taitoAnimalCarcasses(fromFiscalYear: 2022) {
				    fiscalYear total note
				    pets { cats dogs others } foundOnStreets { cats dogs others } all { cats dogs others }
				  }
				}""")
			.execute()
			// the table writes 元 for 2019, the first year of Reiwa, next to 2019
			.path("dogs[0].fiscalYear")
			.entity(Integer.class)
			.isEqualTo(2019)
			.path("dogs[0].registeredDogs")
			.entity(Integer.class)
			.isEqualTo(6798)
			.path("dogs[0].vaccinationTags")
			.entity(Integer.class)
			.isEqualTo(4971)
			.path("dogs[0].reissuedVaccinationTags")
			.entity(Integer.class)
			.isEqualTo(18)
			.path("years[*].fiscalYear")
			.entityList(Integer.class)
			.satisfies((years) -> assertThat(years).hasSize(14).startsWith(2009).endsWith(2022))
			.path("carcasses[0].pets.cats")
			.entity(Integer.class)
			.isEqualTo(55)
			.path("carcasses[0].pets.dogs")
			.entity(Integer.class)
			.isEqualTo(22)
			.path("carcasses[0].pets.others")
			.entity(Integer.class)
			.isEqualTo(45)
			.path("carcasses[0].foundOnStreets.cats")
			.entity(Integer.class)
			.isEqualTo(40)
			.path("carcasses[0].foundOnStreets.dogs")
			.entity(Integer.class)
			.isEqualTo(0)
			.path("carcasses[0].all.others")
			.entity(Integer.class)
			.isEqualTo(140)
			.path("carcasses[0].total")
			.entity(Integer.class)
			.isEqualTo(257)
			.path("carcasses[0].note")
			.entity(String.class)
			.isEqualTo("単位:件_(注)都道上の動物死体処理件数含む");
	}

	@Test
	void rabiesVaccinationsOfKomae() {
		this.graphQl.document("""
				{
				  komaeRabiesVaccinations {
				    fiscalYear eligibleDogs vaccinatedDogs vaccinationRate atGroupSessions atAnimalHospitals
				  }
				}""")
			.execute()
			.path("komaeRabiesVaccinations[*].fiscalYear")
			.entityList(Integer.class)
			.containsExactly(2017, 2018, 2019, 2020, 2021, 2022, 2023)
			.path("komaeRabiesVaccinations[*].vaccinationRate")
			.entityList(Double.class)
			.containsExactly(68.8, 73.4, 73.4, 71.9, 77.1, 72.4, 74.2)
			.path("komaeRabiesVaccinations[6].eligibleDogs")
			.entity(Integer.class)
			.isEqualTo(3013)
			.path("komaeRabiesVaccinations[6].vaccinatedDogs")
			.entity(Integer.class)
			.isEqualTo(2235)
			// the table has 0 dogs at the group vaccination days of fiscal 2020
			.path("komaeRabiesVaccinations[3].atGroupSessions")
			.entity(Integer.class)
			.isEqualTo(0)
			.path("komaeRabiesVaccinations[3].atAnimalHospitals")
			.entity(Integer.class)
			.isEqualTo(2167);
	}

	@Test
	void animalsOfTheZoosByClassFromBilingualHeaders() {
		this.graphQl.document("""
				{
				  ueno: tokyoZooAnimals(zoo: UENO) {
				    zoo name japaneseName fiscalYear species animals classes { name japaneseName species animals }
				  }
				  both: tokyoZooAnimals { zoo fiscalYear animals }
				  tama: tokyoZooAnimals(zoo: TAMA) { classes { name animals } }
				  aquarium: tokyoZooAnimals(zoo: KASAI) { zoo }
				}""")
			.execute()
			.path("ueno[*].fiscalYear")
			.entityList(Integer.class)
			.containsExactly(2022, 2023, 2024)
			.path("ueno[2].name")
			.entity(String.class)
			.isEqualTo("Ueno Zoological Gardens")
			.path("ueno[2].japaneseName")
			.entity(String.class)
			.isEqualTo("恩賜上野動物園")
			.path("ueno[2].species")
			.entity(Integer.class)
			.isEqualTo(288)
			.path("ueno[2].animals")
			.entity(Integer.class)
			.isEqualTo(2572)
			.path("ueno[2].classes[*].name")
			.entityList(String.class)
			.containsExactly("Mammals", "Birds", "Reptiles", "Amphibians", "Fish", "Others")
			.path("ueno[2].classes[0].japaneseName")
			.entity(String.class)
			.isEqualTo("ほ乳類")
			.path("ueno[2].classes[0].species")
			.entity(Integer.class)
			.isEqualTo(84)
			.path("ueno[2].classes[0].animals")
			.entity(Integer.class)
			.isEqualTo(1044)
			.path("both[*].zoo")
			.entityList(String.class)
			.containsExactly("UENO", "UENO", "UENO", "TAMA", "TAMA", "TAMA")
			.path("both[5].animals")
			.entity(Integer.class)
			.isEqualTo(16277)
			// the table of Tama writes ほ乳類 Mammals ／種類 Species, with one more space, and
			// counts insects where Ueno counts others
			.path("tama[2].classes[*].name")
			.entityList(String.class)
			.containsExactly("Mammals", "Birds", "Reptiles", "Amphibians", "Fish", "Insects")
			.path("tama[2].classes[0].animals")
			.entity(Integer.class)
			.isEqualTo(447)
			.path("tama[2].classes[5].animals")
			.entity(Integer.class)
			.isEqualTo(14938)
			.path("aquarium")
			.entityList(Object.class)
			.hasSize(0);
	}

	@Test
	void visitorsOfTheZoosByYearAndOfUenoByMonth() {
		this.graphQl
			.document(
					"""
							{
							  ueno: tokyoZooVisitors(zoo: UENO) {
							    zoo fiscalYear openDays visitors paidVisitors paidAdults paidJuniorHighStudents
							    paidGroupAdults paidGroupJuniorHighStudents freeVisitors dailyAverage
							  }
							  all: tokyoZooVisitors { zoo name fiscalYear visitors }
							  months: uenoZooMonthlyVisitors { fiscalYear year month openDays visitors paidVisitors freeVisitors dailyAverage }
							}""")
			.execute()
			// the table of Ueno has 3 rows for the years and 12 for the months of 2024
			.path("ueno[*].fiscalYear")
			.entityList(Integer.class)
			.containsExactly(2022, 2023, 2024)
			.path("ueno[2].openDays")
			.entity(Integer.class)
			.isEqualTo(316)
			.path("ueno[2].visitors")
			.entity(Integer.class)
			.isEqualTo(3362664)
			.path("ueno[2].paidVisitors")
			.entity(Integer.class)
			.isEqualTo(2299829)
			.path("ueno[2].paidAdults")
			.entity(Integer.class)
			.isEqualTo(2167860)
			.path("ueno[2].paidJuniorHighStudents")
			.entity(Integer.class)
			.isEqualTo(86702)
			.path("ueno[2].paidGroupAdults")
			.entity(Integer.class)
			.isEqualTo(44453)
			.path("ueno[2].paidGroupJuniorHighStudents")
			.entity(Integer.class)
			.isEqualTo(814)
			.path("ueno[2].freeVisitors")
			.entity(Integer.class)
			.isEqualTo(1062835)
			.path("ueno[2].dailyAverage")
			.entity(Integer.class)
			.isEqualTo(10641)
			.path("all[*].zoo")
			.entityList(String.class)
			.containsExactly("UENO", "UENO", "UENO", "TAMA", "TAMA", "TAMA", "INOKASHIRA", "INOKASHIRA", "INOKASHIRA",
					"KASAI", "KASAI", "KASAI")
			.path("all[5].visitors")
			.entity(Integer.class)
			.isEqualTo(884626)
			.path("all[8].visitors")
			.entity(Integer.class)
			.isEqualTo(703873)
			.path("all[11].name")
			.entity(String.class)
			.isEqualTo("Tokyo Sea Life Park")
			.path("all[11].visitors")
			.entity(Integer.class)
			.isEqualTo(1327855)
			// a fiscal year starts in April, so January to March are in the next year
			.path("months[*].month")
			.entityList(Integer.class)
			.containsExactly(4, 5, 6, 7, 8, 9, 10, 11, 12, 1, 2, 3)
			.path("months[*].year")
			.entityList(Integer.class)
			.containsExactly(2024, 2024, 2024, 2024, 2024, 2024, 2024, 2024, 2024, 2025, 2025, 2025)
			.path("months[1].visitors")
			.entity(Integer.class)
			.isEqualTo(410234)
			.path("months[1].dailyAverage")
			.entity(Integer.class)
			.isEqualTo(14146)
			.path("months[11].openDays")
			.entity(Integer.class)
			.isEqualTo(27)
			.path("months[11].freeVisitors")
			.entity(Integer.class)
			.isEqualTo(133386);
	}

}
