package org.springframework.samples.petclinic.tokyo;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import graphql.schema.DataFetcher;
import graphql.schema.DataFetchingEnvironment;

import org.springframework.samples.petclinic.tokyo.TokyoYearbookTables.Column;
import org.springframework.samples.petclinic.tokyo.TokyoYearbookTables.Table;
import org.springframework.samples.petclinic.upstream.InvalidArgumentException;
import org.springframework.samples.petclinic.upstream.RestUpstreams;

/**
 * Fetches one table of the Tokyo Statistical Yearbook and returns its rows under the
 * field names of the schema. Every table of the catalogue is read with the same request,
 * so one class serves all of them, with the columns of its table from
 * <code>tokyo-yearbook/tables.json</code>.
 * <p>
 * A table by district starts with the columns 地域コード, the code of the district, 地域, its
 * name, and District, its name in English. A row is a ward, a city, a town or a village
 * when 地域 names one of the 62 municipalities of Tokyo. Every other row is an area: a sum
 * such as 東京都 or 区部, or a row of its own such as 都外, outside Tokyo. The column 地域階層
 * numbers the levels of a table, and it is left out, because the same level has another
 * number from table to table.
 * <p>
 * Every other table is returned as it is, with the number of each row.
 */
class TokyoYearbookFetcher implements DataFetcher<List<Map<String, Object>>> {

	static final String AREA = "AREA";

	private final Table table;

	private final TokyoOpenDataApi tokyo;

	// the fields of a row that come before the columns of the table
	private final List<String> sharedFields;

	TokyoYearbookFetcher(Table table, TokyoOpenDataApi tokyo) {
		this.table = table;
		this.tokyo = tokyo;
		this.sharedFields = table.byDistrict() ? List.of("code", "district", "japaneseName") : List.of("row");
	}

	@Override
	public List<Map<String, Object>> get(DataFetchingEnvironment environment) {
		String sortBy = environment.getArgument("sortBy");
		boolean descending = "DESC".equals(String.valueOf((Object) environment.getArgument("order")));
		Integer limit = environment.getArgument("limit");
		// a field that the table does not have is refused before the request goes out
		Comparator<Map<String, Object>> order = (sortBy != null && !sortBy.isBlank())
				? order(sortBy.strip(), descending) : null;
		List<Map<String, Object>> rows = RestUpstreams
			.call(TokyoTables.TOKYO,
					() -> this.tokyo.rows(this.table.apiId(), TokyoOpenDataApi.MAX_LIMIT, TokyoOpenDataApi.EVERYTHING))
			.hits()
			.stream()
			.map(this::row)
			.collect(Collectors.toCollection(ArrayList::new));
		rows = this.table.byDistrict()
				? ofDistricts(rows, environment.getArgument("kind"), environment.getArgument("district"))
				: containing(rows, environment.getArgument("search"));
		if (order != null) {
			rows.sort(order);
		}
		return (limit != null && limit >= 0 && limit < rows.size()) ? rows.subList(0, limit) : rows;
	}

	/**
	 * One row under the names of the schema.
	 */
	private Map<String, Object> row(Map<String, Object> cells) {
		Map<String, Object> row = new LinkedHashMap<>();
		if (this.table.byDistrict()) {
			String japaneseName = name(cells.get("地域"));
			TokyoMunicipality municipality = TokyoMunicipality.known(japaneseName);
			row.put("code", TokyoCells.count(cells.get("地域コード")));
			row.put("district", TokyoCells.text(cells.get("District")));
			row.put("japaneseName", japaneseName);
			row.put("kind", (municipality != null) ? municipality.kind().name() : AREA);
			if (this.table.mark()) {
				row.put("mark", TokyoCells.text(cells.get("マーク Mark")));
			}
		}
		else {
			row.put("row", TokyoCells.count(cells.get("row")));
		}
		for (Column column : this.table.columns()) {
			Object cell = cells.get(column.header());
			row.put(column.name(), switch (column.type()) {
				case "Int" -> TokyoCells.count(cell);
				case "Float" -> TokyoCells.decimal(cell);
				default -> TokyoCells.text(cell);
			});
		}
		return row;
	}

	// some tables write a name with spaces inside, such as 区 部
	private static String name(Object cell) {
		String text = TokyoCells.text(cell);
		return (text != null) ? text.replaceAll("[\\s\\u3000]+", "") : null;
	}

	/**
	 * The rows of a table by district that a query asked for. Without a kind and a
	 * district the areas are left out, so a list of districts does not start with their
	 * sum.
	 */
	private List<Map<String, Object>> ofDistricts(List<Map<String, Object>> rows, String kind, String district) {
		if (district != null && !district.isBlank()) {
			rows = named(rows, district.strip());
		}
		else if (kind == null) {
			rows.removeIf((row) -> AREA.equals(row.get("kind")));
		}
		if (kind != null) {
			rows.removeIf((row) -> !kind.equals(row.get("kind")));
		}
		return rows;
	}

	/**
	 * The rows of one district. The name is the one of a row, in English or in Japanese,
	 * such as Tokyo-to or 区部, or a name of a municipality as a client may write it, such
	 * as Shibuya or Shibuya City.
	 */
	private List<Map<String, Object>> named(List<Map<String, Object>> rows, String district) {
		List<Map<String, Object>> exact = rows.stream()
			.filter((row) -> district.equalsIgnoreCase((String) row.get("district"))
					|| district.equals(row.get("japaneseName")))
			.collect(Collectors.toCollection(ArrayList::new));
		if (!exact.isEmpty()) {
			return exact;
		}
		// refuses a name that Tokyo does not have, with the names it takes
		String japaneseName = TokyoMunicipality.named(district).japaneseName();
		return rows.stream()
			.filter((row) -> japaneseName.equals(String.valueOf(row.get("japaneseName")).replace('ヶ', 'ケ')))
			.collect(Collectors.toCollection(ArrayList::new));
	}

	/**
	 * The rows in which a text column contains the text a query searched for.
	 */
	private List<Map<String, Object>> containing(List<Map<String, Object>> rows, String search) {
		if (search == null || search.isBlank()) {
			return rows;
		}
		String wanted = plain(search);
		List<String> textColumns = this.table.columns()
			.stream()
			.filter((column) -> column.type().equals("String"))
			.map(Column::name)
			.toList();
		rows.removeIf((row) -> textColumns.stream()
			.noneMatch((column) -> row.get(column) != null && plain((String) row.get(column)).contains(wanted)));
		return rows;
	}

	// full-width letters and digits compare as their half-width forms
	private static String plain(String text) {
		return Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).strip();
	}

	/**
	 * The order by one field of the row. A row without a value in the field comes last in
	 * both directions.
	 */
	private Comparator<Map<String, Object>> order(String sortBy, boolean descending) {
		boolean text = sortBy.equals("district") || sortBy.equals("japaneseName");
		if (!this.sharedFields.contains(sortBy)) {
			Column column = this.table.columns()
				.stream()
				.filter((candidate) -> candidate.name().equals(sortBy))
				.findFirst()
				.orElseThrow(() -> new InvalidArgumentException(
						"%s does not have a field named %s to sort by. Its fields are: %s.".formatted(
								this.table.field(), sortBy,
								this.table.columns().stream().map(Column::name).collect(Collectors.joining(", ")))));
			text = column.type().equals("String");
		}
		Comparator<Object> values = text ? Comparator.comparing(Object::toString, String.CASE_INSENSITIVE_ORDER)
				: Comparator.comparingDouble((value) -> ((Number) value).doubleValue());
		Comparator<Object> direction = descending ? values.reversed() : values;
		return Comparator.comparing((Map<String, Object> row) -> row.get(sortBy), Comparator.nullsLast(direction));
	}

}
