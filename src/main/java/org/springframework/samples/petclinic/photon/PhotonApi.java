package org.springframework.samples.petclinic.photon;

import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.registry.ImportHttpServices;

/**
 * The API of Photon, a search engine over the data of OpenStreetMap. komoot runs a public
 * instance at <code>https://photon.komoot.io</code> that works without a key, and asks
 * for fair use: heavy use is throttled. Each method is one request, and a null leaves its
 * parameter out.
 * <p>
 * Where the service differs from the other REST services of the application:
 * <ul>
 * <li>Two endpoints answer two questions. <code>/api</code> searches by text and needs
 * <code>q</code>. Its <code>lat</code> and <code>lon</code> move nearby matches up the
 * list and leave the rest of the world in it. <code>/reverse</code> returns what lies
 * around a point, nearest first, inside a <code>radius</code> in kilometres.</li>
 * <li><code>osm_tag</code> filters by a tag of OpenStreetMap, written
 * <code>key:value</code>. A tag that OpenStreetMap does not use answers 200 with an empty
 * list.</li>
 * <li><code>limit</code> is 15 on <code>/api</code> and 1 on <code>/reverse</code> when
 * it is left out. A value above {@value #MAX_LIMIT} is lowered to {@value #MAX_LIMIT}
 * without a notice, and an answer does not hold a total.</li>
 * <li><code>lang</code> takes <code>en</code>, <code>de</code>, <code>fr</code> or
 * <code>default</code>, which gives the names as they are written locally. Any other
 * language answers 400, <code>ja</code> included. With <code>en</code>, a place that
 * OpenStreetMap holds without an English name keeps its local name.</li>
 * <li>The answer is GeoJSON, whose coordinates are longitude first and latitude
 * second.</li>
 * <li>A parameter that an endpoint does not know answers 400, and so does
 * <code>radius=0</code>.</li>
 * </ul>
 */
@HttpExchange(accept = MediaType.APPLICATION_JSON_VALUE)
interface PhotonApi {

	/**
	 * The most places one request returns.
	 */
	int MAX_LIMIT = 50;

	/**
	 * Searches the places of the world by text, best match first.
	 * @param q the text to search for
	 * @param osmTag a tag to keep, such as <code>amenity:veterinary</code>
	 * @param countrycode the two letters of a country to keep, such as <code>JP</code>
	 * @param lat with <code>lon</code>, a point whose surroundings rank higher
	 */
	@GetExchange("/api")
	Features search(@RequestParam String q, @RequestParam(name = "osm_tag", required = false) String osmTag,
			@RequestParam(required = false) String countrycode, @RequestParam(required = false) Double lat,
			@RequestParam(required = false) Double lon, @RequestParam String lang, @RequestParam int limit);

	/**
	 * Returns the places around a point, nearest first.
	 * @param radius the distance from the point in kilometres, above 0
	 * @param osmTag a tag to keep, such as <code>amenity:veterinary</code>
	 */
	@GetExchange("/reverse")
	Features reverse(@RequestParam double lat, @RequestParam double lon, @RequestParam double radius,
			@RequestParam(name = "osm_tag", required = false) String osmTag, @RequestParam String lang,
			@RequestParam int limit);

	/**
	 * A GeoJSON feature collection.
	 */
	record Features(List<Feature> features) {

		public Features {
			features = (features != null) ? features : List.of();
		}

	}

	/**
	 * One place. The properties keep the names Photon gives them, such as
	 * <code>osm_key</code> and <code>countrycode</code>.
	 */
	record Feature(Map<String, Object> properties, Geometry geometry) {

	}

	/**
	 * The point of a place: its longitude, then its latitude.
	 */
	record Geometry(List<Double> coordinates) {

	}

	/**
	 * Registers the interface as an HTTP service in the group <code>photon</code>, whose
	 * base URL and timeouts come from <code>spring.http.serviceclient.photon.*</code>.
	 */
	@Configuration(proxyBeanMethods = false)
	@ImportHttpServices(group = "photon", types = PhotonApi.class)
	class Registration {

	}

}
