"""Writes the GraphQL schema, the table of operations and the mock mappings for the tables of the Tokyo
Statistical Yearbook of 2024, from the answers of the tables themselves.

    python3 generate.py <folder with the answers of the tables> <project root> [--check]

The folder holds one JSON file for each table, as POST /api/{apiId}/json?limit=1000 with the body {}
returned it. The recordings of the mock profile are such a folder:

    python3 tools/tokyo-yearbook/generate.py src/main/resources/mock-upstreams/__files/tokyo-yearbook .

A table becomes one field of Query and one type. A column becomes a field of that type, named after the
English part of its header: "公衆浴場 Public baths／総数 Total" becomes publicBathsTotal, and the header
itself is the description of the field. A column is Int when every cell is a whole number, Float when a
cell has decimals, and String otherwise. titles.json has the title of each table in English and in
Japanese, as the yearbook prints them, and tables.py the names of the fields that were chosen by hand.

A table is left out when one of its headers cannot be named this way. The run lists these tables.
"""
import glob, json, os, re, shutil, sys, unicodedata

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from tables import NAMES, SKIP

# the columns that the tables with a row for each district share
DISTRICT = ["地域階層", "地域コード", "地域", "District", "マーク Mark"]
# a header in Japanese alone that names the period of a row; the next column has it in English
PERIODS = {"年次", "年度", "年度末", "年末", "年度平均", "年", "年月"}
EMPTY = {"", "-", "－", "―", "…", "X", "x", "Ｘ", "*", "＊"}
INT_MAX = 2**31 - 1
# headers in Japanese alone that every table uses the same way: a code, which is a number
CODES = {"地域コード": "districtCode", "地区コード": "districtCode", "階層コード": "levelCode"}
JAPANESE = re.compile(r"[぀-ゟ゠-ヺー-ヿ一-鿿々〆]")
NAME = re.compile(r"[_A-Za-z][_0-9A-Za-z]*")


def squash(text):
    return re.sub(r"[\s　]+", "", text)


def english(header, numbers_of_the_japanese=False):
    """The English words of a header, level by level. In each level the English follows the Japanese,
    so it is the text after the last Japanese character, without the marks of footnotes such as 1)."""
    words = []
    for level in header.split("／"):
        level = unicodedata.normalize("NFKC", level)
        # a unit in brackets is Japanese and English too, such as (個 pieces)
        level = re.sub(r"\(([^()]*)\)", lambda unit: "(" + JAPANESE.sub("", unit.group(1)) + ")", level)
        last = max((m.end() for m in JAPANESE.finditer(level)), default=0)
        text = re.sub(r"(?<![A-Za-z0-9(])\d\)", " ", level[last:])
        text = re.sub(r"[^A-Za-z0-9]+", " ", text).strip()
        if re.search(r"[A-Za-z]", text):
            if numbers_of_the_japanese:
                words += re.findall(r"\d+", level[:last])
            words += text.split()
        elif re.fullmatch(r"(19|20)\d\d", text):
            words += ["year", text]
    return words


def camel(words):
    name = ""
    for word in words:
        # two numbers in a row stay apart: Oct 1 1920 is oct1_1920
        name += ("_" if name[-1:].isdigit() and word[:1].isdigit() else "") + word[:1].upper() + word[1:].lower()
    name = name[:1].lower() + name[1:]
    return ("n" + name) if name[:1].isdigit() else name


def number(cell):
    if isinstance(cell, bool):
        return None
    if isinstance(cell, (int, float)):
        return cell
    if isinstance(cell, str):
        # a cell can start with the mark of a footnote, as in 5)12，730
        text = re.sub(r"^\d\)", "", squash(unicodedata.normalize("NFKC", cell))).replace(",", "")
        if re.fullmatch(r"-?\d+", text):
            return int(text)
        if re.fullmatch(r"-?\d+\.\d+", text):
            return float(text)
    return None


def kind_of(cells):
    values = [c for c in cells if not (c is None or (isinstance(c, str) and squash(c) in EMPTY))]
    numbers = [number(c) for c in values]
    if not values:
        # a column without a single value, which the yearbook fills with - or …
        return "Int"
    if all(n is not None for n in numbers):
        whole = all(isinstance(n, int) or float(n).is_integer() for n in numbers)
        if whole and not any(isinstance(c, str) and "." in c for c in values):
            return "Int" if max(abs(n) for n in numbers) <= INT_MAX else "Float"
        return "Float"
    return "String"


def municipal(row):
    """Whether the code of a row is the one of a ward, a city, a town or a village of Tokyo. A code that
    ends in 00, 60 or 80 is the one of a county or of a branch office on the islands."""
    code = squash(str(row.get("地域コード")))
    if not code.isdigit():
        return False
    code = int(code)
    return 13101 <= code <= 13123 or 13201 <= code <= 13229 or (13301 <= code <= 13499 and code % 100 not in (0, 20, 60, 80))


def is_japanese_alone(header):
    return not english(header)


def is_english_alone(header):
    return bool(english(header)) and not JAPANESE.search(unicodedata.normalize("NFKC", header))


def columns_of(hits, shape):
    """The columns of a table as fields: their names, headers and types. Returns the columns and the
    reasons why the table cannot be generated, which is an empty list for most tables."""
    reserved = {"code", "district", "japaneseName", "kind", "mark"} if shape == "district" else {"row"}
    headers = [h for h in hits[0] if h != "row" and not (shape == "district" and h in DISTRICT)]
    named, reasons = [], []
    for position, header in enumerate(headers):
        following = headers[position + 1] if position + 1 < len(headers) else ""
        if re.fullmatch(r"column\d+|\s*", header):
            reasons.append(f"a column without a header ({header!r})")
        elif not is_japanese_alone(header):
            named.append((header, None))
        elif is_english_alone(following):
            # the same column twice: in Japanese, then in English
            if squash(header) not in PERIODS:
                named.append((header, camel(english(following)) + "Japanese"))
        elif squash(header) in CODES:
            named.append((header, CODES[squash(header)]))
        elif squash(header).endswith("階層"):
            # the level of a row in the hierarchy of the table, a number
            named.append((header, "level"))
        else:
            reasons.append(f"a header without English ({header!r})")
    names = [given or camel(english(header)) for header, given in named]
    # when two columns share their English, the numbers of the Japanese half tell them apart:
    # 3人 Persons and 4人 Persons become 3Persons and 4Persons
    twice = {name for name in names if names.count(name) > 1 or name in reserved}
    names = [camel(english(header, True)) if name in twice and not given else name for (header, given), name in zip(named, names)]
    for position, name in enumerate(names):
        if names.count(name) > 1 or name in reserved:
            reasons.append(f"two columns named {name}")
        elif not NAME.fullmatch(name):
            reasons.append(f"{name!r} is not a GraphQL name")
    columns = [{"name": name, "header": header, "type": kind_of([r.get(header) for r in hits])} for (header, _), name in zip(named, names)]
    return columns, reasons


def without_marker(part):
    """A title without the number of its table or the mark of its part."""
    return re.sub(r"^(\d+-\d+|\(\d+\)|[a-z](?=\s))\s*", "", unicodedata.normalize("NFKC", part)).strip()


def number_of(parts):
    """The number of a table as the yearbook writes it: 2-7 (3), or 17-18 (1) a."""
    return " ".join(re.match(r"(\d+-\d+|\(\d+\)|[a-z](?=\s))", unicodedata.normalize("NFKC", part)).group(1) for part in parts)


def field_name(parts, brackets=False):
    text = " ".join(without_marker(part) for part in parts)
    if not brackets:
        text = re.sub(r"\([^()]*\)", " ", text)
    words = re.findall(r"[A-Za-z0-9]+", text.replace("'", ""))
    return "tokyo" + "".join(word[:1].upper() + word[1:].lower() for word in words)


def escaped(text):
    return " ".join(text.split()).replace("\\", "\\\\").replace('"', '\\"')


def main():
    source, root = sys.argv[1], sys.argv[2]
    check = "--check" in sys.argv
    titles = json.load(open(os.path.join(HERE, "titles.json")))
    by_japanese_title = {squash(unicodedata.normalize("NFKC", "".join(t["japanese"]))): key for key, t in titles.items()}

    answers = {}
    for path in glob.glob(os.path.join(source, "*.json")):
        answer = json.load(open(path))
        key = by_japanese_title.get(squash(unicodedata.normalize("NFKC", answer["metadata"]["dataTitle"])))
        if key:
            answers[key] = (answer, path)

    tables, left_out = [], []
    for key in sorted(answers):
        answer, path = answers[key]
        if key in SKIP:
            left_out.append((key, SKIP[key])); continue
        hits = answer["hits"]
        # a table is read by district when it has the columns of the districts and rows for municipalities
        shape = "district" if "地域コード" in hits[0] and "District" in hits[0] and sum(1 for r in hits if municipal(r)) >= 10 else "plain"
        columns, reasons = columns_of(hits, shape)
        if not columns:
            reasons.append("no column left")
        if reasons:
            left_out.append((key, "; ".join(sorted(set(reasons))))); continue
        tables.append({"key": key, "shape": shape, "apiId": answer["metadata"]["apiId"], "path": path, "rows": len(hits),
                       "mark": "マーク Mark" in hits[0], "columns": columns, "parts": titles[key]})

    # the names of the fields: chosen by hand, or the words of the title
    names = {t["key"]: NAMES.get(t["key"]) or field_name(t["parts"]["english"]) for t in tables}
    for t in tables:
        if list(names.values()).count(names[t["key"]]) > 1 and t["key"] not in NAMES:
            names[t["key"]] = field_name(t["parts"]["english"], brackets=True)
    for t in tables:
        if list(names.values()).count(names[t["key"]]) > 1:
            raise SystemExit(f"two tables named {names[t['key']]}: give one a name in tables.py")
        t["field"] = names[t["key"]]
        t["table"] = number_of(t["parts"]["english"])
        t["title"] = ", ".join(without_marker(p) if i == 0 else " ".join(p.split()) for i, p in enumerate(t["parts"]["english"]))
        t["japaneseTitle"] = " ".join(" ".join(p.split()) for p in t["parts"]["japanese"])

    print(f"{len(tables)} tables, {sum(t['shape'] == 'district' for t in tables)} with a row for each district, "
          f"{sum(len(t['columns']) for t in tables)} columns; {len(left_out)} left out")
    for key, reason in left_out:
        print(f"  left out {key} {' / '.join(titles[key]['english'])[:60]}: {reason[:110]}")
    if check:
        for t in tables:
            print(f"{t['key']} {t['shape'][0]} {t['field']} ({len(t['columns'])})")
        return

    folder = os.path.join(root, "src/main/resources/graphql/tokyo-yearbook")
    shutil.rmtree(folder, ignore_errors=True)
    os.makedirs(folder)
    open(os.path.join(folder, "yearbook.graphqls"), "w").write(HEADER)
    chapters = {}
    for t in tables:
        chapters.setdefault(int(t["table"].split("-")[0]), []).append(t)
    for chapter, of_chapter in sorted(chapters.items()):
        out = [f"# The Tokyo Statistical Yearbook of 2024, chapter {chapter}. This file is generated: yearbook.graphqls in this\n# folder says how.\n\nextend type Query {{\n"]
        out += [query_field(t) for t in of_chapter]
        out.append("}\n")
        out += [row_type(t) for t in of_chapter]
        open(os.path.join(folder, f"chapter-{chapter:02d}.graphqls"), "w").write("\n".join(out))

    operations = [{"field": t["field"], "shape": t["shape"], "apiId": t["apiId"], "table": t["table"], "title": t["title"],
                   "japaneseTitle": t["japaneseTitle"], "mark": t["mark"] and t["shape"] == "district", "columns": t["columns"]} for t in tables]
    os.makedirs(os.path.join(root, "src/main/resources/tokyo-yearbook"), exist_ok=True)
    json.dump({"tables": operations}, open(os.path.join(root, "src/main/resources/tokyo-yearbook/tables.json"), "w"), ensure_ascii=False, indent=1)

    files = os.path.join(root, "src/main/resources/mock-upstreams/__files/tokyo-yearbook")
    os.makedirs(files, exist_ok=True)
    mappings = []
    for t in tables:
        target = os.path.join(files, t["field"] + ".json")
        if os.path.abspath(t["path"]) != os.path.abspath(target):
            shutil.copy(t["path"], target)
        mappings.append({"name": f"Tokyo Statistical Yearbook 2024, table {t['table']}: {t['title']}", "priority": 2,
            "request": {"method": "POST", "urlPath": f"/tokyo-open-data/api/{t['apiId']}/json", "headers": {"Content-Type": {"contains": "application/json"}}, "bodyPatterns": [{"equalToJson": "{}"}]},
            "response": {"status": 200, "headers": {"Content-Type": "application/json"}, "bodyFileName": f"tokyo-yearbook/{t['field']}.json"},
            "metadata": {"description": f"Recorded from POST https://service.api.metro.tokyo.lg.jp/api/{t['apiId']}/json?limit=1000 with the body {{}}, on 27 November 2026: all rows of the table"}})
    json.dump({"mappings": mappings}, open(os.path.join(root, "src/main/resources/mock-upstreams/mappings/tokyo-yearbook.json"), "w"), ensure_ascii=False, indent=1)
    print("written")


def listed(t):
    return ", ".join(c["name"] for c in t["columns"][:6]) + (" and more" if len(t["columns"]) > 6 else "")


def query_field(t):
    type_name = t["field"][0].upper() + t["field"][1:]
    first = t["columns"][0]["name"]
    if t["shape"] == "district":
        return f'''	"""
	{t["title"]}. Table {t["table"]} of the Tokyo Statistical Yearbook of 2024, {t["japaneseTitle"]}, with a row
	for each district of Tokyo. Each row has code, district, japaneseName and kind, and the columns of the table,
	such as {listed(t)}.
	kind keeps the rows of one kind: WARD for the 23 wards, CITY, TOWN or VILLAGE, or AREA for the sums such
	as Tokyo-to and All ku. Without kind the list holds the wards, cities, towns and villages and leaves the
	sums out. district keeps one district by its name, such as Shibuya-ku, 渋谷区 or Tokyo-to.
	sortBy takes the name of a field of the row, and order is ASC for the lowest first or DESC for the highest
	first: kind: WARD, sortBy: "{first}", order: DESC, limit: 3 returns the three wards with the highest
	{first}. Without sortBy the rows keep the order of the table. limit is the number of rows to return,
	and without it the list holds all rows.
	"""
	{t["field"]}(
		"Keeps the rows of one kind. Leave it out for the wards, cities, towns and villages."
		kind: TokyoDistrictKind
		"One district, such as Shibuya-ku, 渋谷区 or Tokyo-to."
		district: String
		"The name of the field to sort by. A row without a value in that field comes last."
		sortBy: String
		"ASC for the lowest first, which is the default, or DESC for the highest first."
		order: SortOrder
		"The number of rows to return."
		limit: Int
	): [{type_name}!]
'''
    return f'''	"""
	{t["title"]}. Table {t["table"]} of the Tokyo Statistical Yearbook of 2024, {t["japaneseTitle"]}, which has
	{t["rows"]} rows. Each row has row, its number in the table, and the columns of the table, such as
	{listed(t)}.
	search keeps the rows in which a text column contains the given text, in upper or lower case.
	sortBy takes the name of a field of the row, and order is ASC for the lowest first or DESC for the highest
	first: sortBy: "{first}", order: DESC, limit: 3 returns the three rows with the highest {first}.
	Without sortBy the rows keep the order of the table. limit is the number of rows to return, and without
	it the list holds all rows.
	"""
	{t["field"]}(
		"Keeps the rows in which a text column contains this text."
		search: String
		"The name of the field to sort by. A row without a value in that field comes last."
		sortBy: String
		"ASC for the lowest first, which is the default, or DESC for the highest first."
		order: SortOrder
		"The number of rows to return."
		limit: Int
	): [{type_name}!]
'''


def row_type(t):
    type_name = t["field"][0].upper() + t["field"][1:]
    out = [f'"One row of table {t["table"]} of the Tokyo Statistical Yearbook of 2024: {escaped(t["title"])}."\ntype {type_name} {{']
    if t["shape"] == "district":
        out.append('	"The code of the district, such as 13113 for Shibuya-ku. The wards are 13101 to 13123."\n	code: Int')
        out.append('	"The name of the district in English, as the yearbook prints it, such as Shibuya-ku."\n	district: String')
        out.append('	"The name of the district in Japanese, such as 渋谷区."\n	japaneseName: String')
        out.append('	"Whether the row is a ward, a city, a town, a village or a sum of several districts."\n	kind: TokyoDistrictKind!')
        if t["mark"]:
            out.append('	"A mark the yearbook puts on a row to point to a note."\n	mark: String')
    else:
        out.append('	"The number of the row in the table, from 1."\n	row: Int')
    for c in t["columns"]:
        # a header can hold quotation marks, as in 畳小売業 "Tatami" mat stores
        out.append(f'	"{escaped(c["header"])}"\n	{c["name"]}: {c["type"]}')
    out.append("}\n")
    return "\n".join(out)


HEADER = '''# The Tokyo Statistical Yearbook of Reiwa 6 (2024). The Bureau of General Affairs of the Tokyo
# Metropolitan Government publishes each table of the yearbook as an API of its own in the Tokyo open
# data catalogue, under CC BY. They come from the same API as the dog registrations, and the header of
# tokyo-open-data.graphqls describes how that API is queried.
#
# The files in this folder are generated, one for each chapter of the yearbook.
# tools/tokyo-yearbook/generate.py wrote them from the answers of the tables, together with
# src/main/resources/tokyo-yearbook/tables.json, which holds the id of each table and the column behind
# each field. TokyoYearbookFetcher serves every field from that file.
#
# How a table becomes a field:
#
# - The title of a table is the one the yearbook prints, in English and in Japanese, from its pages at
#   https://www.toukei.metro.tokyo.lg.jp/tnenkan/tn-eindex.htm. The catalogue has the Japanese title alone.
# - A header is Japanese and English in one, and a header with several levels joins them with ／,
#   such as 公衆浴場 Public baths／総数 Total. The field takes its name from the English words,
#   publicBathsTotal, and the header is its description.
# - Some tables have a column twice, in Japanese and then in English, such as 区分 and Classification.
#   The English one is the field classification and the Japanese one classificationJapanese. A period
#   in the Japanese calendar, such as 年度 next to Fiscal year, is left out.
# - A column is Int when every cell is a whole number and Float when a cell has decimals. A cell
#   without a number, such as - or …, is null.
# - A table with a row for each district has the columns 地域コード, the code of the district, 地域, its
#   name, and District, its name in English, such as Chiyoda-ku. They are the fields code,
#   japaneseName and district of every row. kind says whether a row is a ward, a city, a town or a
#   village, or AREA for a sum such as Tokyo-to or All ku.
# - The API returns the numbers without their units. Many headers name theirs, and for the others the
#   yearbook prints the unit above the table.

"The kind of a row in a table of the Tokyo Statistical Yearbook that has a row for each district."
enum TokyoDistrictKind {
	"One of the 23 special wards, such as Shibuya-ku."
	WARD
	"One of the 26 cities, such as Hachioji-shi."
	CITY
	"One of the 5 towns, such as Okutama-machi."
	TOWN
	"One of the 8 villages, such as Hinohara-mura."
	VILLAGE
	"""
	A row that is not one municipality. Most are sums, such as Tokyo-to for all of Tokyo, All ku for the 23
	wards and All shi for the cities. A table can have rows of its own too, such as Outside Tokyo-to or Others.
	"""
	AREA
}
'''

if __name__ == "__main__":
    main()
