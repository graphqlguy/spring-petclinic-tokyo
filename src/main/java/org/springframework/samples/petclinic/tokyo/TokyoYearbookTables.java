package org.springframework.samples.petclinic.tokyo;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

import tools.jackson.databind.json.JsonMapper;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

/**
 * Serves the tables of the Tokyo Statistical Yearbook of 2024 that have a row for each
 * ward, one root field for each table. A generator wrote the fields and their types in
 * <code>graphql/tokyo-yearbook.graphqls</code> and the table of operations in
 * <code>tokyo-yearbook/tables.json</code> from the answers of the tables, and one
 * {@link TokyoYearbookFetcher} for each field reads its table.
 */
@Configuration(proxyBeanMethods = false)
class TokyoYearbookTables {

	static final String OPERATIONS = "tokyo-yearbook/tables.json";

	@Bean
	RuntimeWiringConfigurer tokyoYearbookFields(TokyoOpenDataApi tokyo, JsonMapper mapper) {
		List<Table> tables = read(mapper);
		return (wiring) -> wiring.type("Query", (query) -> {
			tables.forEach((table) -> query.dataFetcher(table.field(), new TokyoYearbookFetcher(table, tokyo)));
			return query;
		});
	}

	static List<Table> read(JsonMapper mapper) {
		try (InputStream operations = new ClassPathResource(OPERATIONS).getInputStream()) {
			return mapper.readValue(operations, Operations.class).tables();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	record Operations(List<Table> tables) {

	}

	/**
	 * One table of the yearbook.
	 *
	 * @param field the root field that returns the table
	 * @param apiId the id of the table in the Tokyo open data catalogue
	 * @param table the number of the table in the yearbook, such as 19-7
	 * @param title the title in English, a translation made for this project
	 * @param japaneseTitle the title as the catalogue has it
	 * @param mark whether the table has the column マーク Mark
	 * @param columns the columns of the table, after the ones every table shares
	 */
	record Table(String field, String apiId, String table, String title, String japaneseTitle, boolean mark,
			List<Column> columns) {

	}

	/**
	 * One column of a table.
	 *
	 * @param name the field of the row in the schema
	 * @param header the header of the column, as the API returns it
	 * @param type Int, Float or String
	 */
	record Column(String name, String header, String type) {

	}

}
