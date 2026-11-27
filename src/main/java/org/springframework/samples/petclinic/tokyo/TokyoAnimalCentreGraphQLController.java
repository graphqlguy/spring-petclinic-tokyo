package org.springframework.samples.petclinic.tokyo;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Answers the queries on animal welfare in Tokyo from three tables of the Bureau of
 * Public Health: the animals its Animal Care and Consultation Center took in, the animal
 * welfare promoters of each municipality, and whom to call about a lost dog or cat.
 */
@Controller
class TokyoAnimalCentreGraphQLController {

	private static final String TOTAL_ROW = "合計";

	// the four areas and offices of the table of contacts, in English
	private static final Map<String, String> AREAS = Map.of("23区", "The 23 special wards", "多摩地域", "The Tama area",
			"八王子市内", "Hachioji City", "町田市内", "Machida City");

	private static final Map<String, String> OFFICES = Map.of("動物愛護相談センター", "Animal Care and Consultation Center",
			"動物愛護相談センター多摩支所", "Animal Care and Consultation Center, Tama Branch", "八王子市保健所",
			"Hachioji City Public Health Center", "町田市保健所", "Machida City Public Health Center");

	private final TokyoTables tables;

	TokyoAnimalCentreGraphQLController(TokyoTables tables) {
		this.tables = tables;
	}

	@QueryMapping
	List<Intake> tokyoAnimalCentreIntake(@Argument Integer fromFiscalYear, @Argument Integer toFiscalYear) {
		return this.tables.rows(TokyoTable.ANIMAL_CENTRE_INTAKE)
			.stream()
			.map(Intake::of)
			.filter(Objects::nonNull)
			.filter((intake) -> within(intake.fiscalYear(), fromFiscalYear, toFiscalYear))
			.toList();
	}

	@QueryMapping
	Promoters tokyoAnimalWelfarePromoters(@Argument String municipality, @Argument TokyoMunicipality.Kind kind) {
		// a name that Tokyo does not have is refused before the request goes out
		String wanted = (municipality != null) ? TokyoMunicipality.named(municipality).japaneseName() : null;
		List<Map<String, Object>> rows = this.tables.rows(TokyoTable.ANIMAL_WELFARE_PROMOTERS);
		Integer total = rows.stream()
			.filter((row) -> TOTAL_ROW.equals(TokyoCells.text(row.get("区市町村名"))))
			.map((row) -> TokyoCells.count(row.get("人数（人）")))
			.findFirst()
			.orElse(null);
		List<PromoterCount> counts = rows.stream()
			.map(PromoterCount::of)
			.filter(Objects::nonNull)
			.filter((count) -> wanted == null || count.japaneseName().equals(wanted))
			.filter((count) -> kind == null || count.kind() == kind)
			.toList();
		return new Promoters(total, counts);
	}

	@QueryMapping
	List<LostPetContact> tokyoLostPetContacts() {
		return this.tables.rows(TokyoTable.LOST_PET_CONTACTS)
			.stream()
			.map(LostPetContact::of)
			.filter(Objects::nonNull)
			.toList();
	}

	static boolean within(int fiscalYear, Integer from, Integer to) {
		return (from == null || fiscalYear >= from) && (to == null || fiscalYear <= to);
	}

	/**
	 * The animals the center took in during one fiscal year.
	 */
	record Intake(int fiscalYear, String japaneseFiscalYear, Integer adultDogs, Integer puppies, Integer adultCats,
			Integer kittens, Integer otherAnimals, Integer total) {

		static Intake of(Map<String, Object> row) {
			Integer fiscalYear = TokyoCells.fiscalYear(row.get("年度"));
			if (fiscalYear == null) {
				return null;
			}
			return new Intake(fiscalYear, TokyoCells.text(row.get("年度")), TokyoCells.count(row.get("成犬")),
					TokyoCells.count(row.get("こ犬")), TokyoCells.count(row.get("成猫")), TokyoCells.count(row.get("こ猫")),
					TokyoCells.count(row.get("うさぎ等")), TokyoCells.count(row.get("総取扱数")));
		}

	}

	/**
	 * The promoters of the municipalities a query asked for, and the total of the table.
	 */
	record Promoters(Integer totalOfTokyo, List<PromoterCount> municipalities) {

	}

	/**
	 * The promoters of one municipality.
	 */
	record PromoterCount(String municipality, String japaneseName, TokyoMunicipality.Kind kind, Integer promoters) {

		static PromoterCount of(Map<String, Object> row) {
			String japaneseName = TokyoCells.text(row.get("区市町村名"));
			if (japaneseName == null || japaneseName.equals(TOTAL_ROW)) {
				return null;
			}
			TokyoMunicipality municipality = TokyoMunicipality.ofJapaneseName(japaneseName);
			return new PromoterCount(municipality.name(), municipality.japaneseName(), municipality.kind(),
					TokyoCells.count(row.get("人数（人）")));
		}

	}

	/**
	 * The office to call for one area. The English names are null for an area or an
	 * office that is new to the table.
	 */
	record LostPetContact(String area, String japaneseArea, String office, String japaneseOffice, String phone) {

		static LostPetContact of(Map<String, Object> row) {
			String area = TokyoCells.text(row.get("逃がした地域"));
			String office = TokyoCells.text(row.get("連絡先"));
			if (area == null || office == null) {
				return null;
			}
			return new LostPetContact(AREAS.get(area), area, OFFICES.get(office), office,
					TokyoCells.text(row.get("電話番号")));
		}

	}

}
