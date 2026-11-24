package org.springframework.samples.petclinic.photon;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

import graphql.GraphQLContext;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.samples.petclinic.photon.PhotonApi.Features;
import org.springframework.samples.petclinic.photon.PhotonPlace.Point;
import org.springframework.samples.petclinic.upstream.InvalidArgumentException;
import org.springframework.samples.petclinic.upstream.RestUpstreams;
import org.springframework.samples.petclinic.upstream.ResultPages;
import org.springframework.stereotype.Controller;

/**
 * Answers the <code>photon*</code> queries of the GraphQL schema from Photon, a search
 * engine over the data of OpenStreetMap.
 * <p>
 * Photon has one endpoint that searches by text and one that returns the places around a
 * point, and <code>photonSearch</code> and <code>photonNearby</code> are these two. The
 * field <code>nearby</code> of a place joins them: a query finds a place by its name and
 * asks what lies around it, which costs one request for the search and one for each place
 * whose <code>nearby</code> it selects.
 */
@Controller
class PhotonGraphQLController {

	static final String PHOTON = "Photon, the search over OpenStreetMap";

	/**
	 * The number of places one query may select <code>nearby</code> on. Each of them is a
	 * request to a service that asks for fair use.
	 */
	static final int MAX_NEARBY_PLACES = 5;

	private static final String NEARBY_COUNT = PhotonGraphQLController.class.getName() + ".nearby";

	private final PhotonApi photon;

	PhotonGraphQLController(PhotonApi photon) {
		this.photon = photon;
	}

	@QueryMapping
	List<PhotonPlace> photonSearch(@Argument String query, @Argument String tag, @Argument String countryCode,
			@Argument Double latitude, @Argument Double longitude, @Argument String language, @Argument int limit) {
		String q = PhotonArguments.query(query);
		String osmTag = PhotonArguments.tag(tag);
		String country = PhotonArguments.countryCode(countryCode);
		Point near = PhotonArguments.point(latitude, longitude);
		String lang = PhotonArguments.language(language);
		int size = ResultPages.pageSize(limit);
		Features found = RestUpstreams.call(PHOTON, () -> this.photon.search(q, osmTag, country,
				(near != null) ? near.latitude() : null, (near != null) ? near.longitude() : null, lang, size));
		// the order is Photon's: the best match first
		return found.features()
			.stream()
			.map((feature) -> PhotonPlace.of(feature, near))
			.filter(Objects::nonNull)
			.limit(size)
			.toList();
	}

	@QueryMapping
	List<PhotonPlace> photonNearby(@Argument double latitude, @Argument double longitude, @Argument String tag,
			@Argument double radiusKm, @Argument String language, @Argument int limit) {
		return around(PhotonArguments.point(latitude, longitude), null, tag, radiusKm, language, limit);
	}

	/**
	 * The places around one place of an answer, without the place itself.
	 */
	@SchemaMapping(typeName = "PhotonPlace")
	List<PhotonPlace> nearby(PhotonPlace place, @Argument String tag, @Argument double radiusKm,
			@Argument String language, @Argument int limit, GraphQLContext context) {
		AtomicInteger asked = context.computeIfAbsent(NEARBY_COUNT, (key) -> new AtomicInteger());
		if (asked.incrementAndGet() > MAX_NEARBY_PLACES) {
			throw new InvalidArgumentException(
					"One query can select nearby on %d places, and this one selects it on more. Give the field that returns the places a limit of %d or less."
						.formatted(MAX_NEARBY_PLACES, MAX_NEARBY_PLACES));
		}
		return around(place.point(), place, tag, radiusKm, language, limit);
	}

	private List<PhotonPlace> around(Point point, PhotonPlace itself, String tag, double radiusKm, String language,
			int limit) {
		String osmTag = PhotonArguments.tag(tag);
		double radius = PhotonArguments.radius(radiusKm);
		String lang = PhotonArguments.language(language);
		int size = ResultPages.pageSize(limit);
		// the place a query started from can be in the answer, and it is dropped below
		int ask = (itself != null) ? Math.min(size + 1, PhotonApi.MAX_LIMIT) : size;
		Features found = RestUpstreams.call(PHOTON,
				() -> this.photon.reverse(point.latitude(), point.longitude(), radius, osmTag, lang, ask));
		// Photon filters by the radius and sorts by the distance itself. Both are
		// repeated here, so that a recorded answer, which holds the places of one radius,
		// serves a smaller radius in the mock profile.
		return found.features()
			.stream()
			.map((feature) -> PhotonPlace.of(feature, point))
			.filter(Objects::nonNull)
			.filter((place) -> itself == null || !Objects.equals(place.osmUrl(), itself.osmUrl()))
			.filter((place) -> place.distanceMeters() <= radius * 1000)
			.sorted(Comparator.comparingInt(PhotonPlace::distanceMeters))
			.limit(size)
			.toList();
	}

}
