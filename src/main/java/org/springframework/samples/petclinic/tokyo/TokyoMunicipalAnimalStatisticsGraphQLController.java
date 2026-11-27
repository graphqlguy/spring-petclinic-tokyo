package org.springframework.samples.petclinic.tokyo;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.ToIntFunction;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Answers the queries on the statistics that three municipalities of Tokyo publish about
 * their own animals: Fuchu City, Taito City and Komae City. Each table has one row for a
 * fiscal year, and each field returns the rows from the oldest year to the newest.
 */
@Controller
class TokyoMunicipalAnimalStatisticsGraphQLController {

	private final TokyoTables tables;

	TokyoMunicipalAnimalStatisticsGraphQLController(TokyoTables tables) {
		this.tables = tables;
	}

	@QueryMapping
	List<FuchuDogRegistration> fuchuDogRegistrations(@Argument Integer fromFiscalYear, @Argument Integer toFiscalYear) {
		return years(TokyoTable.FUCHU_DOG_REGISTRATIONS, FuchuDogRegistration::of, FuchuDogRegistration::fiscalYear,
				fromFiscalYear, toFiscalYear);
	}

	@QueryMapping
	List<FuchuDogBites> fuchuDogBites(@Argument Integer fromFiscalYear, @Argument Integer toFiscalYear) {
		return years(TokyoTable.FUCHU_DOG_BITES, FuchuDogBites::of, FuchuDogBites::fiscalYear, fromFiscalYear,
				toFiscalYear);
	}

	@QueryMapping
	List<TaitoDogRegistration> taitoDogRegistrations(@Argument Integer fromFiscalYear, @Argument Integer toFiscalYear) {
		return years(TokyoTable.TAITO_DOG_REGISTRATIONS, TaitoDogRegistration::of, TaitoDogRegistration::fiscalYear,
				fromFiscalYear, toFiscalYear);
	}

	@QueryMapping
	List<TaitoAnimalCarcasses> taitoAnimalCarcasses(@Argument Integer fromFiscalYear, @Argument Integer toFiscalYear) {
		return years(TokyoTable.TAITO_ANIMAL_CARCASSES, TaitoAnimalCarcasses::of, TaitoAnimalCarcasses::fiscalYear,
				fromFiscalYear, toFiscalYear);
	}

	@QueryMapping
	List<KomaeRabiesVaccination> komaeRabiesVaccinations(@Argument Integer fromFiscalYear,
			@Argument Integer toFiscalYear) {
		return years(TokyoTable.KOMAE_RABIES_VACCINATIONS, KomaeRabiesVaccination::of,
				KomaeRabiesVaccination::fiscalYear, fromFiscalYear, toFiscalYear);
	}

	/**
	 * Reads a table with one row for a fiscal year, and keeps the years a query asked
	 * for. A row without a year is left out.
	 */
	private <T> List<T> years(TokyoTable table, Function<Map<String, Object>, T> read, ToIntFunction<T> fiscalYear,
			Integer from, Integer to) {
		return this.tables.rows(table)
			.stream()
			.map(read)
			.filter(Objects::nonNull)
			.filter((year) -> TokyoAnimalCentreGraphQLController.within(fiscalYear.applyAsInt(year), from, to))
			.sorted(Comparator.comparingInt(fiscalYear))
			.toList();
	}

	/**
	 * The registered dogs of Fuchu City in one fiscal year. Until fiscal 1984 the city
	 * counted the vaccination tags of two rounds a year. The column of the second round
	 * holds 0 for fiscal 1985 to 1988 and <code>…</code> from fiscal 1989 on.
	 */
	record FuchuDogRegistration(int fiscalYear, Integer registeredDogs, Integer vaccinationTagsFirstRound,
			Integer vaccinationTagsSecondRound, Integer deathNotices) {

		static FuchuDogRegistration of(Map<String, Object> row) {
			Integer fiscalYear = TokyoCells.fiscalYear(row.get("年度"));
			if (fiscalYear == null) {
				return null;
			}
			return new FuchuDogRegistration(fiscalYear, TokyoCells.count(row.get("登録数")),
					TokyoCells.count(row.get("狂犬病予防注射済票交付数_1回目")), TokyoCells.count(row.get("狂犬病予防注射済票交付数_2回目")),
					TokyoCells.count(row.get("死亡届出数")));
		}

	}

	/**
	 * The dog bites reported in Fuchu City in one fiscal year, by the dog that bit.
	 */
	record FuchuDogBites(int fiscalYear, Integer total, Integer byRegisteredVaccinatedDogs,
			Integer byRegisteredUnvaccinatedDogs, Integer byUnregisteredVaccinatedDogs,
			Integer byUnregisteredUnvaccinatedDogs, Integer byUnknownDogs, Integer tethered, Integer notTethered) {

		static FuchuDogBites of(Map<String, Object> row) {
			Integer fiscalYear = TokyoCells.fiscalYear(row.get("年度"));
			if (fiscalYear == null) {
				return null;
			}
			return new FuchuDogBites(fiscalYear, TokyoCells.count(row.get("総数")),
					TokyoCells.count(row.get("咬傷犬_登録犬_注射犬")), TokyoCells.count(row.get("咬傷犬_登録犬_未注射犬")),
					TokyoCells.count(row.get("咬傷犬_未登録犬_注射犬")), TokyoCells.count(row.get("咬傷犬_未登録犬_未注射犬")),
					TokyoCells.count(row.get("咬傷犬_不明犬")), TokyoCells.count(row.get("けい留_あり")),
					TokyoCells.count(row.get("けい留_なし")));
		}

	}

	/**
	 * The registered dogs of Taito City at the end of one fiscal year. The table names
	 * the year twice, as a year of the Japanese era and as a year of the Gregorian
	 * calendar, and the second one is read.
	 */
	record TaitoDogRegistration(int fiscalYear, Integer registeredDogs, Integer vaccinationTags,
			Integer reissuedVaccinationTags) {

		static TaitoDogRegistration of(Map<String, Object> row) {
			Integer fiscalYear = TokyoCells.fiscalYear(row.get("西暦"));
			if (fiscalYear == null) {
				return null;
			}
			return new TaitoDogRegistration(fiscalYear, TokyoCells.count(row.get("登録数(年度末現在)(頭)")),
					TokyoCells.count(row.get("注射済票交付数(枚)")), TokyoCells.count(row.get("注射済票交付数(枚)(再交付内数)")));
		}

	}

	/**
	 * The dead animals Taito City collected in one fiscal year.
	 */
	record TaitoAnimalCarcasses(int fiscalYear, AnimalCounts pets, AnimalCounts foundOnStreets, AnimalCounts all,
			Integer total, String note) {

		static TaitoAnimalCarcasses of(Map<String, Object> row) {
			Integer fiscalYear = TokyoCells.fiscalYear(row.get("西暦"));
			if (fiscalYear == null) {
				return null;
			}
			return new TaitoAnimalCarcasses(fiscalYear, AnimalCounts.of(row, "有料分（ペット）"),
					AnimalCounts.of(row, "無料分（道路上等）"), AnimalCounts.of(row, "小計"), TokyoCells.count(row.get("合計")),
					TokyoCells.text(row.get("備考")));
		}

	}

	/**
	 * Counts of cats, dogs and other animals, from three columns that share the start of
	 * their header.
	 */
	record AnimalCounts(Integer cats, Integer dogs, Integer others) {

		static AnimalCounts of(Map<String, Object> row, String headerStart) {
			return new AnimalCounts(TokyoCells.count(row.get(headerStart + "猫")),
					TokyoCells.count(row.get(headerStart + "犬")), TokyoCells.count(row.get(headerStart + "その他")));
		}

	}

	/**
	 * The rabies vaccinations of Komae City in one fiscal year.
	 */
	record KomaeRabiesVaccination(int fiscalYear, Integer eligibleDogs, Integer vaccinatedDogs, Double vaccinationRate,
			Integer atGroupSessions, Integer atAnimalHospitals) {

		static KomaeRabiesVaccination of(Map<String, Object> row) {
			Integer fiscalYear = TokyoCells.fiscalYear(row.get("年度（西暦）"));
			if (fiscalYear == null) {
				return null;
			}
			return new KomaeRabiesVaccination(fiscalYear, TokyoCells.count(row.get("対象頭数")),
					TokyoCells.count(row.get("接種頭数")), TokyoCells.decimal(row.get("接種率（％）")),
					TokyoCells.count(row.get("接種内訳（集合）")), TokyoCells.count(row.get("接種内訳（個別）")));
		}

	}

}
