package org.springframework.samples.petclinic.tokyo;

import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import org.springframework.web.service.registry.ImportHttpServices;

/**
 * The open data API of the Tokyo Metropolitan Government, at
 * <code>https://service.api.metro.tokyo.lg.jp</code>. It answers without a key. Each
 * table of the catalogue is an API of its own, with an id in the path, and
 * <code>https://spec.api.metro.tokyo.lg.jp/spec/{apiId}</code> documents it.
 * <p>
 * The service differs from the other REST services of this project in these ways:
 * <ul>
 * <li>A read is a <code>POST</code>. A <code>GET</code> answers
 * <code>405 Method Not Allowed</code>.</li>
 * <li>The filters, the columns to return and the sort order travel in a JSON body, and
 * only <code>limit</code> and <code>offset</code> are query parameters. The body is
 * required: <code>{}</code> returns every row, and a request without a JSON body answers
 * <code>415 Unsupported Media Type</code>.</li>
 * <li><code>limit</code> is 100 when it is left out and 1000 at most.</li>
 * <li>An error arrives with an empty body. <code>400 Bad Request</code> covers a column
 * the table does not have and a limit above 1000, and the answer does not say which of
 * the two it was.</li>
 * <li>A row is an object whose keys are the column headers of the published spreadsheet,
 * in Japanese, plus <code>row</code>, the number of the row.</li>
 * </ul>
 */
@HttpExchange(accept = MediaType.APPLICATION_JSON_VALUE)
interface TokyoOpenDataApi {

	/**
	 * The body that asks for every row and every column.
	 */
	Map<String, Object> EVERYTHING = Map.of();

	/**
	 * The largest number of rows one request returns.
	 */
	int MAX_LIMIT = 1000;

	/**
	 * Reads the rows of one table.
	 * @param apiId the id of the table's API, as the catalogue gives it
	 * @param limit the number of rows to return, 1000 at most
	 * @param search the columns, the filters and the sort order, or {@link #EVERYTHING}
	 */
	@PostExchange(url = "/api/{apiId}/json", contentType = MediaType.APPLICATION_JSON_VALUE)
	Rows rows(@PathVariable String apiId, @RequestParam int limit, @RequestBody Map<String, Object> search);

	/**
	 * The answer of a table.
	 *
	 * @param total the number of rows that match the search
	 * @param subtotal the number of rows in this answer
	 * @param hits the rows, each with the column headers of the table as its keys
	 */
	record Rows(int total, int subtotal, List<Map<String, Object>> hits) {

		public Rows {
			hits = (hits != null) ? hits : List.of();
		}

	}

	/**
	 * Registers the interface as an HTTP service in the group
	 * <code>tokyo-open-data</code>, whose base URL and timeouts come from
	 * <code>spring.http.serviceclient.tokyo-open-data.*</code>.
	 */
	@Configuration(proxyBeanMethods = false)
	@ImportHttpServices(group = "tokyo-open-data", types = TokyoOpenDataApi.class)
	class Registration {

	}

}
