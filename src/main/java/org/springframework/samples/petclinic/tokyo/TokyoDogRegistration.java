package org.springframework.samples.petclinic.tokyo;

import java.util.List;

import org.springframework.samples.petclinic.system.SortOrder;

/**
 * The dogs of one municipality of Tokyo in one fiscal year, as the
 * <code>TokyoDogRegistration</code> type of the GraphQL schema. The dataset has one row
 * for each municipality and two columns for each year, and this record is one
 * municipality in one year.
 *
 * @param municipality the name in Latin letters, for example Setagaya-ku
 * @param japaneseName the name as the dataset writes it, for example 世田谷区
 * @param kind whether the municipality is a ward, a city, a town or a village
 * @param fiscalYear the year in which the fiscal year starts, for example 2022 for April
 * 2022 to March 2023
 * @param registeredDogs the dogs registered with the municipality
 * @param rabiesVaccinations the dogs vaccinated against rabies in that year
 * @param vaccinationRate the vaccinated dogs as a percentage of the registered dogs, with
 * one decimal. It is a component because GraphQL Java reads the components of a record
 * that is not public, and cannot read another method of it when Spring Boot DevTools
 * loads the class.
 */
record TokyoDogRegistration(String municipality, String japaneseName, TokyoMunicipality.Kind kind, int fiscalYear,
		Integer registeredDogs, Integer rabiesVaccinations, Double vaccinationRate) {

	TokyoDogRegistration(String municipality, String japaneseName, TokyoMunicipality.Kind kind, int fiscalYear,
			Integer registeredDogs, Integer rabiesVaccinations) {
		this(municipality, japaneseName, kind, fiscalYear, registeredDogs, rabiesVaccinations,
				rate(registeredDogs, rabiesVaccinations));
	}

	static Double rate(Integer registeredDogs, Integer rabiesVaccinations) {
		if (registeredDogs == null || rabiesVaccinations == null || registeredDogs == 0) {
			return null;
		}
		return Math.round(1000.0 * rabiesVaccinations / registeredDogs) / 10.0;
	}

	/**
	 * One page of registrations, as the <code>TokyoDogRegistrationPage</code> type.
	 */
	record Page(List<TokyoDogRegistration> registrations, int page, int totalPages, int totalRegistrations) {

	}

	/**
	 * The sums of one fiscal year across municipalities, as the
	 * <code>TokyoDogRegistrationTotal</code> type.
	 *
	 * @param municipalities the number of municipalities in the sums
	 * @param vaccinationRate the vaccinated dogs as a percentage of the registered dogs
	 */
	record Total(int fiscalYear, int municipalities, int registeredDogs, int rabiesVaccinations,
			Double vaccinationRate) {

		Total(int fiscalYear, int municipalities, int registeredDogs, int rabiesVaccinations) {
			this(fiscalYear, municipalities, registeredDogs, rabiesVaccinations,
					rate(registeredDogs, rabiesVaccinations));
		}

	}

	/**
	 * The <code>TokyoDogRegistrationSort</code> input of the schema.
	 */
	record Sort(SortField field, SortOrder order) {

	}

	enum SortField {

		MUNICIPALITY, REGISTERED_DOGS, RABIES_VACCINATIONS, VACCINATION_RATE

	}

}
