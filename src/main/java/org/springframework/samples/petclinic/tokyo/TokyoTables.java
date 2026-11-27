package org.springframework.samples.petclinic.tokyo;

import java.util.List;
import java.util.Map;

import org.springframework.samples.petclinic.upstream.RestUpstreams;
import org.springframework.stereotype.Component;

/**
 * Reads whole tables of the Tokyo open data catalogue. The tables behind the schema have
 * between 3 and 84 rows, so one request returns a table, and the fields filter and page
 * in memory. One recorded answer for each table then serves every question in the
 * <code>mock</code> profile.
 */
@Component
class TokyoTables {

	static final String TOKYO = "The open data API of the Tokyo Metropolitan Government";

	private final TokyoOpenDataApi tokyo;

	TokyoTables(TokyoOpenDataApi tokyo) {
		this.tokyo = tokyo;
	}

	/**
	 * Returns every row of a table, with the column headers as {@link TokyoCells#tidy}
	 * leaves them.
	 */
	List<Map<String, Object>> rows(TokyoTable table) {
		return RestUpstreams
			.call(TOKYO, () -> this.tokyo.rows(table.apiId(), TokyoOpenDataApi.MAX_LIMIT, TokyoOpenDataApi.EVERYTHING))
			.hits()
			.stream()
			.map(TokyoCells::tidy)
			.toList();
	}

}
