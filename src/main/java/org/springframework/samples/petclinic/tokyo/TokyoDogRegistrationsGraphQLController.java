package org.springframework.samples.petclinic.tokyo;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.samples.petclinic.system.SortOrder;
import org.springframework.samples.petclinic.tokyo.TokyoDogRegistration.Sort;
import org.springframework.samples.petclinic.tokyo.TokyoDogRegistration.Total;
import org.springframework.samples.petclinic.upstream.InvalidArgumentException;
import org.springframework.samples.petclinic.upstream.RestUpstreams;
import org.springframework.samples.petclinic.upstream.ResultPages;
import org.springframework.stereotype.Controller;

/**
 * Answers the <code>tokyoDogRegistration*</code> queries of the GraphQL schema from the
 * open data API of the Tokyo Metropolitan Government.
 * <p>
 * Every query costs one request, which reads the whole dataset: 62 rows of about 1 KB
 * each. The service can filter, sort and choose columns itself, in the body of the
 * request. The application filters, sorts and pages in memory all the same, because a
 * question about one fiscal year needs two columns of every row, and one recorded answer
 * then serves every question in the <code>mock</code> profile.
 */
@Controller
class TokyoDogRegistrationsGraphQLController {

	static final String TOKYO = "The open data API of the Tokyo Metropolitan Government";

	private final TokyoOpenDataApi tokyo;

	private final String apiId;

	TokyoDogRegistrationsGraphQLController(TokyoOpenDataApi tokyo,
			@Value("${petclinic.upstream.tokyo-open-data.dog-registrations-api}") String apiId) {
		this.tokyo = tokyo;
		this.apiId = apiId;
	}

	@QueryMapping
	TokyoDogRegistration.Page tokyoDogRegistrations(@Argument Integer fiscalYear, @Argument String municipality,
			@Argument TokyoMunicipality.Kind kind, @Argument Sort sort, @Argument int page, @Argument int size) {
		// a name that Tokyo does not have is refused before the request goes out
		String wanted = (municipality != null) ? TokyoMunicipality.named(municipality).japaneseName() : null;
		List<TokyoDogRegistration> all = registrations();
		int year = (fiscalYear != null) ? knownYear(all, fiscalYear) : newestYear(all);
		List<TokyoDogRegistration> matches = all.stream()
			.filter((registration) -> registration.fiscalYear() == year)
			.filter((registration) -> wanted == null || registration.japaneseName().equals(wanted))
			.filter((registration) -> kind == null || registration.kind() == kind)
			.toList();
		return ResultPages.page(sorted(matches, sort), page, size, TokyoDogRegistration.Page::new);
	}

	@QueryMapping
	List<TokyoDogRegistration> tokyoDogRegistrationHistory(@Argument String municipality) {
		String wanted = TokyoMunicipality.named(municipality).japaneseName();
		return registrations().stream().filter((registration) -> registration.japaneseName().equals(wanted)).toList();
	}

	@QueryMapping
	List<Total> tokyoDogRegistrationTotals(@Argument TokyoMunicipality.Kind kind) {
		Map<Integer, List<TokyoDogRegistration>> years = registrations().stream()
			.filter((registration) -> kind == null || registration.kind() == kind)
			.collect(Collectors.groupingBy(TokyoDogRegistration::fiscalYear, TreeMap::new, Collectors.toList()));
		return years.entrySet()
			.stream()
			.map((year) -> new Total(year.getKey(), year.getValue().size(),
					sum(year.getValue(), TokyoDogRegistration::registeredDogs),
					sum(year.getValue(), TokyoDogRegistration::rabiesVaccinations)))
			.toList();
	}

	private List<TokyoDogRegistration> registrations() {
		return TokyoDogRegistrationTable.read(RestUpstreams
			.call(TOKYO, () -> this.tokyo.rows(this.apiId, TokyoOpenDataApi.MAX_LIMIT, TokyoOpenDataApi.EVERYTHING))
			.hits());
	}

	private static int newestYear(List<TokyoDogRegistration> registrations) {
		return registrations.stream().mapToInt(TokyoDogRegistration::fiscalYear).max().orElse(0);
	}

	private static int knownYear(List<TokyoDogRegistration> registrations, int fiscalYear) {
		if (registrations.stream().noneMatch((registration) -> registration.fiscalYear() == fiscalYear)) {
			throw new InvalidArgumentException("The dataset holds the fiscal years %d to %d, and %d is outside them."
				.formatted(registrations.stream().mapToInt(TokyoDogRegistration::fiscalYear).min().orElse(0),
						newestYear(registrations), fiscalYear));
		}
		return fiscalYear;
	}

	/**
	 * Sorts by one field, and keeps the order of the dataset without one. A municipality
	 * without a number comes last in both directions.
	 */
	private static List<TokyoDogRegistration> sorted(List<TokyoDogRegistration> registrations, Sort sort) {
		if (sort == null || sort.field() == null) {
			return registrations;
		}
		boolean descending = (sort.order() == SortOrder.DESC);
		Comparator<TokyoDogRegistration> order = switch (sort.field()) {
			case MUNICIPALITY -> {
				Comparator<TokyoDogRegistration> byName = Comparator.comparing(TokyoDogRegistration::municipality,
						String.CASE_INSENSITIVE_ORDER);
				yield descending ? byName.reversed() : byName;
			}
			case REGISTERED_DOGS -> byNumber((registration) -> number(registration.registeredDogs()), descending);
			case RABIES_VACCINATIONS ->
				byNumber((registration) -> number(registration.rabiesVaccinations()), descending);
			case VACCINATION_RATE -> byNumber(TokyoDogRegistration::vaccinationRate, descending);
		};
		return registrations.stream().sorted(order).toList();
	}

	private static Comparator<TokyoDogRegistration> byNumber(Function<TokyoDogRegistration, Double> number,
			boolean descending) {
		Comparator<Double> order = descending ? Comparator.reverseOrder() : Comparator.naturalOrder();
		return Comparator.comparing(number, Comparator.nullsLast(order));
	}

	private static Double number(Integer count) {
		return (count != null) ? count.doubleValue() : null;
	}

	private static int sum(List<TokyoDogRegistration> registrations, Function<TokyoDogRegistration, Integer> count) {
		return registrations.stream().map(count).filter((value) -> value != null).mapToInt(Integer::intValue).sum();
	}

}
