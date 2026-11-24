package org.springframework.samples.petclinic.photon;

import java.util.List;
import java.util.Map;

/**
 * A place of OpenStreetMap, as the type <code>PhotonPlace</code> of the GraphQL schema
 * shows it. Photon names its properties in lower case with underscores, and puts the
 * point in a GeoJSON geometry. The record gives them the names of the schema.
 *
 * @param tag the main tag of the place, written as the <code>tag</code> arguments take
 * it, such as <code>amenity:veterinary</code>
 * @param layer what kind of place it is in an address: house, street, locality, district,
 * city, county, state, country or other
 * @param distanceMeters the distance from the point a query asked about, or null when the
 * query did not name a point
 * @param osmUrl the page of the place on openstreetmap.org
 */
record PhotonPlace(String name, String tag, String layer, String houseNumber, String street, String locality,
		String district, String city, String county, String state, String country, String countryCode, String postcode,
		double latitude, double longitude, Integer distanceMeters, String osmUrl) {

	private static final Map<String, String> OSM_TYPES = Map.of("N", "node", "W", "way", "R", "relation");

	/**
	 * Maps one feature of an answer.
	 * @param feature the feature as Photon sent it
	 * @param from the point to measure the distance from, or null
	 * @return the place, or null for a feature without a point
	 */
	static PhotonPlace of(PhotonApi.Feature feature, Point from) {
		Point point = Point.of(feature.geometry());
		if (point == null) {
			return null;
		}
		Map<String, Object> properties = (feature.properties() != null) ? feature.properties() : Map.of();
		return new PhotonPlace(text(properties, "name"), tag(properties), text(properties, "type"),
				text(properties, "housenumber"), text(properties, "street"), text(properties, "locality"),
				text(properties, "district"), text(properties, "city"), text(properties, "county"),
				text(properties, "state"), text(properties, "country"), text(properties, "countrycode"),
				text(properties, "postcode"), point.latitude(), point.longitude(),
				(from != null) ? from.metersTo(point) : null, osmUrl(properties));
	}

	Point point() {
		return new Point(this.latitude, this.longitude);
	}

	private static String tag(Map<String, Object> properties) {
		String key = text(properties, "osm_key");
		String value = text(properties, "osm_value");
		return (key != null && value != null) ? key + ":" + value : null;
	}

	private static String osmUrl(Map<String, Object> properties) {
		String type = OSM_TYPES.get(text(properties, "osm_type"));
		Object id = properties.get("osm_id");
		return (type != null && id != null) ? "https://www.openstreetmap.org/" + type + "/" + id : null;
	}

	private static String text(Map<String, Object> properties, String name) {
		Object value = properties.get(name);
		return (value != null) ? value.toString() : null;
	}

	/**
	 * A point on the Earth, in degrees.
	 */
	record Point(double latitude, double longitude) {

		// the mean radius of the Earth, which the great-circle distance is computed with
		private static final double EARTH_RADIUS_METERS = 6_371_008.8;

		/**
		 * Reads a GeoJSON point, which holds the longitude first.
		 */
		static Point of(PhotonApi.Geometry geometry) {
			List<Double> coordinates = (geometry != null) ? geometry.coordinates() : null;
			if (coordinates == null || coordinates.size() < 2 || coordinates.get(0) == null
					|| coordinates.get(1) == null) {
				return null;
			}
			return new Point(coordinates.get(1), coordinates.get(0));
		}

		/**
		 * The great-circle distance to another point, by the haversine formula. Photon
		 * sorts and filters by distance and leaves the number out of its answer.
		 */
		int metersTo(Point other) {
			double fromLatitude = Math.toRadians(this.latitude);
			double toLatitude = Math.toRadians(other.latitude);
			double latitudeHalf = Math.sin((toLatitude - fromLatitude) / 2);
			double longitudeHalf = Math.sin(Math.toRadians(other.longitude - this.longitude) / 2);
			double haversine = latitudeHalf * latitudeHalf
					+ Math.cos(fromLatitude) * Math.cos(toLatitude) * longitudeHalf * longitudeHalf;
			return (int) Math.round(2 * EARTH_RADIUS_METERS * Math.asin(Math.sqrt(haversine)));
		}

	}

}
