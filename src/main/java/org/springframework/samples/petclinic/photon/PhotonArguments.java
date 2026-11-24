package org.springframework.samples.petclinic.photon;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.samples.petclinic.photon.PhotonPlace.Point;
import org.springframework.samples.petclinic.upstream.InvalidArgumentException;

/**
 * Checks the arguments of the <code>photon*</code> queries and turns them into the
 * parameters of Photon. Photon answers several mistakes with an empty list, such as a
 * country written as a word, and others with a 400 whose body differs from case to case.
 * A check here answers each of them with a sentence that says what the argument takes.
 */
final class PhotonArguments {

	/**
	 * The smallest radius of a query around a point, in kilometres. Photon answers 400 to
	 * a radius of 0.
	 */
	static final double MIN_RADIUS_KM = 0.1;

	/**
	 * The largest radius of a query around a point, in kilometres.
	 */
	static final double MAX_RADIUS_KM = 50;

	// key:value, a key alone or :value alone, each with an optional ! that excludes it
	private static final Pattern TAG = Pattern.compile("!?[a-z0-9_]+(:!?[a-z0-9_.;-]+)?|:!?[a-z0-9_.;-]+");

	private static final Set<String> COUNTRY_CODES = Set.of(Locale.getISOCountries());

	// local is the word of the schema for what Photon calls default
	private static final Map<String, String> LANGUAGES = Map.of("en", "en", "de", "de", "fr", "fr", "local", "default",
			"default", "default");

	private PhotonArguments() {
	}

	static String query(String query) {
		if (query == null || query.isBlank()) {
			throw new InvalidArgumentException(
					"query takes the text to search for, such as the name of a station, a park or a street.");
		}
		return query.strip();
	}

	/**
	 * A tag in the form Photon filters by, in lower case, or null without one.
	 */
	static String tag(String tag) {
		if (tag == null || tag.isBlank()) {
			return null;
		}
		String osmTag = tag.strip().toLowerCase(Locale.ROOT);
		if (!TAG.matcher(osmTag).matches()) {
			throw new InvalidArgumentException(
					"%s is not a tag as Photon reads it. Write a tag of OpenStreetMap as key:value, such as amenity:veterinary or leisure:dog_park."
						.formatted(tag));
		}
		return osmTag;
	}

	/**
	 * The two letters of a country in upper case, or null without one. The English name
	 * of a country is accepted too, because Photon answers a name with an empty list.
	 */
	static String countryCode(String country) {
		if (country == null || country.isBlank()) {
			return null;
		}
		String code = country.strip().toUpperCase(Locale.ROOT);
		if (COUNTRY_CODES.contains(code)) {
			return code;
		}
		return COUNTRY_CODES.stream()
			.filter((known) -> Locale.of("", known).getDisplayCountry(Locale.ENGLISH).equalsIgnoreCase(country.strip()))
			.findFirst()
			.orElseThrow(() -> new InvalidArgumentException(
					"%s is not a country code. countryCode takes the two letters of a country, such as JP for Japan."
						.formatted(country)));
	}

	/**
	 * The value of Photon's <code>lang</code> parameter for a language of the schema.
	 */
	static String language(String language) {
		String lang = LANGUAGES.get((language != null) ? language.strip().toLowerCase(Locale.ROOT) : "en");
		if (lang == null) {
			throw new InvalidArgumentException(
					"Photon has names in en, de and fr, and local gives the names as they are written in the country, which is Japanese in Japan. %s is not one of these four values."
						.formatted(language));
		}
		return lang;
	}

	/**
	 * The point of a latitude and a longitude that came as two arguments.
	 * @return the point, or null when both were left out
	 */
	static Point point(Double latitude, Double longitude) {
		if (latitude == null && longitude == null) {
			return null;
		}
		if (latitude == null || longitude == null) {
			throw new InvalidArgumentException("latitude and longitude go together: give both, or leave both out.");
		}
		// a model swaps the two often enough that the message names the usual cause
		if (Math.abs(latitude) > 90) {
			throw new InvalidArgumentException(
					"A latitude lies between -90 and 90, and %s is outside that range. Tokyo Station is at latitude 35.681 and longitude 139.767, so check whether the two values are swapped."
						.formatted(latitude));
		}
		if (Math.abs(longitude) > 180) {
			throw new InvalidArgumentException(
					"A longitude lies between -180 and 180, and %s is outside that range.".formatted(longitude));
		}
		return new Point(latitude, longitude);
	}

	/**
	 * The radius a client asked for, moved into the range from {@value #MIN_RADIUS_KM} to
	 * {@value #MAX_RADIUS_KM} kilometres.
	 */
	static double radius(double radiusKm) {
		return Math.min(Math.max(radiusKm, MIN_RADIUS_KM), MAX_RADIUS_KM);
	}

}
