package org.springframework.samples.petclinic.tokyo;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.samples.petclinic.upstream.ResultPages;
import org.springframework.stereotype.Controller;

/**
 * Answers <code>machidaAnimalHospitals</code> from the two lists of animal hospitals that
 * Machida City publishes: the hospitals that hand out vaccination tags and dog licences
 * for the city, and the hospitals it designates for its subsidies. The lists share most
 * of their hospitals, so the field returns each hospital once, with the lists it is on.
 * <p>
 * In the first list, 27 of the 84 rows hold the latitude in the column of the longitude
 * and the longitude in the column of the latitude. They are the 27 hospitals outside
 * Machida. A latitude in Japan lies between 20 and 46, so a value above 90 in that column
 * marks such a row, and its two values are put back.
 */
@Controller
class MachidaAnimalHospitalsGraphQLController {

	private final TokyoTables tables;

	MachidaAnimalHospitalsGraphQLController(TokyoTables tables) {
		this.tables = tables;
	}

	@QueryMapping
	Page machidaAnimalHospitals(@Argument Service service, @Argument String search, @Argument int page,
			@Argument int size) {
		String wanted = (search != null && !search.isBlank()) ? plain(search) : null;
		List<Hospital> matches = hospitals().stream()
			.filter((hospital) -> service == null || hospital.services().contains(service))
			.filter((hospital) -> wanted == null || plain(hospital.name()).contains(wanted)
					|| plain(hospital.address()).contains(wanted))
			.toList();
		return ResultPages.page(matches, page, size, Page::new);
	}

	/**
	 * The hospitals in the order of the first list, followed by the hospitals that are on
	 * the second list alone.
	 */
	private List<Hospital> hospitals() {
		Map<String, Hospital> byName = new LinkedHashMap<>();
		add(byName, TokyoTable.MACHIDA_HOSPITALS_FOR_REGISTRATION, Service.VACCINATION_TAG_AND_DOG_LICENCE);
		add(byName, TokyoTable.MACHIDA_HOSPITALS_FOR_SUBSIDIES, Service.MICROCHIP_AND_NEUTERING_SUBSIDY);
		return new ArrayList<>(byName.values());
	}

	private void add(Map<String, Hospital> byName, TokyoTable list, Service service) {
		for (Map<String, Object> row : this.tables.rows(list)) {
			String name = TokyoCells.text(row.get("動物病院名"));
			if (name == null) {
				continue;
			}
			Hospital listed = byName.get(name);
			if (listed != null) {
				listed.services().add(service);
			}
			else {
				byName.put(name, Hospital.of(name, row, service));
			}
		}
	}

	// full-width letters and digits compare as their half-width forms
	private static String plain(String text) {
		return (text != null) ? Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).strip() : "";
	}

	/**
	 * What a hospital does for the city.
	 */
	enum Service {

		VACCINATION_TAG_AND_DOG_LICENCE, MICROCHIP_AND_NEUTERING_SUBSIDY

	}

	/**
	 * One animal hospital, with the lists it is on.
	 */
	record Hospital(String name, String postcode, String address, String phone, Double latitude, Double longitude,
			Set<Service> services) {

		static Hospital of(String name, Map<String, Object> row, Service service) {
			Double latitude = TokyoCells.decimal(row.get("緯度"));
			Double longitude = TokyoCells.decimal(row.get("経度"));
			if (latitude != null && longitude != null && latitude > 90) {
				Double swapped = latitude;
				latitude = longitude;
				longitude = swapped;
			}
			return new Hospital(name, TokyoCells.text(row.get("郵便番号")), TokyoCells.text(row.get("所在地")),
					TokyoCells.text(row.get("電話番号")), latitude, longitude, EnumSet.of(service));
		}

	}

	/**
	 * One page of hospitals.
	 */
	record Page(List<Hospital> hospitals, int page, int totalPages, int totalHospitals) {

	}

}
