"""Writes the GraphQL schema, the table of operations and the mock mappings for the ward tables of the
Tokyo Statistical Yearbook, from the answers of the tables themselves.

    python3 generate.py <folder with the answers of the tables> <project root> [--check]

The folder holds one JSON file for each table, as POST /api/{apiId}/json?limit=1000 with the body {}
returned it. The recordings of the mock profile are such a folder:

    python3 tools/tokyo-yearbook/generate.py src/main/resources/mock-upstreams/__files/tokyo-yearbook .

A column becomes a field named after the English part of its header: "公衆浴場 Public baths／総数 Total"
becomes publicBathsTotal, and the header itself is the description of the field. A column is Int when
every cell is a whole number, Float when a cell has decimals, and String otherwise.
"""
import glob, json, os, re, shutil, sys, unicodedata
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from tables import TABLES

SOURCE, ROOT = sys.argv[1], sys.argv[2]
CHECK = "--check" in sys.argv
STANDARD = ["row", "地域階層", "地域コード", "地域", "District", "マーク Mark"]
# a header in Japanese alone that names the period of a row; the next column has it in English
PERIODS = {"年次", "年度", "年度末", "年末", "年度平均"}
EMPTY = {"", "-", "－", "―", "…", "X", "x", "Ｘ", "*", "＊"}
INT_MAX = 2**31 - 1

def squash(text):
    return re.sub(r"[\s　]+", "", text)

JAPANESE = re.compile(r"[\u3040-\u309f\u30a0-\u30fa\u30fc-\u30ff\u4e00-\u9fff\u3005\u3006]")

RESERVED = {"code", "district", "japaneseName", "kind", "mark"}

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

def ward(row):
    """The 23 wards have the district codes 13101 to 13123."""
    code = squash(str(row.get("地域コード")))
    return code.isdigit() and 13101 <= int(code) <= 13123

def number(cell):
    if isinstance(cell, bool): return None
    if isinstance(cell, (int, float)): return cell
    if isinstance(cell, str):
        # a cell can start with the mark of a footnote, as in 5)12，730
        text = re.sub(r"^\d\)", "", squash(unicodedata.normalize("NFKC", cell))).replace(",", "")
        if re.fullmatch(r"-?\d+", text): return int(text)
        if re.fullmatch(r"-?\d+\.\d+", text): return float(text)
    return None

def kind_of(cells):
    values = [c for c in cells if not (c is None or (isinstance(c, str) and squash(c) in EMPTY))]
    numbers = [number(c) for c in values]
    if not values:
        # a column without a single value, which the yearbook fills with - or …
        return "Int"
    if all(n is not None for n in numbers):
        if all(isinstance(n, int) or float(n).is_integer() for n in numbers) and not any(isinstance(c, str) and "." in c for c in values):
            return "Int" if max(abs(n) for n in numbers) <= INT_MAX else "Float"
        return "Float"
    return "String"

by_number, problems = {}, []
for path in glob.glob(os.path.join(SOURCE, "*.json")):
    answer = json.load(open(path))
    title = unicodedata.normalize("NFKC", answer["metadata"]["dataTitle"])
    match = re.match(r"\s*(\d+-\d+)\s+(.*)", title)
    if match and "地域コード" in answer["hits"][0]:
        by_number.setdefault(match.group(1), []).append((answer, match.group(2).strip(), path))

operations, sdl, recordings = [], [], {}
for table_number, field, english_title in TABLES:
    candidates = [c for c in by_number.get(table_number, []) if sum(1 for r in c[0]["hits"] if ward(r)) == 23]
    if len(candidates) != 1:
        problems.append(f"{table_number}: {len(candidates)} tables with 23 ward rows"); continue
    answer, japanese_title, recorded = candidates[0]
    recordings[field] = recorded
    hits, api = answer["hits"], answer["metadata"]["apiId"]
    headers = [h for h in hits[0] if h not in STANDARD]
    named = []
    for position, header in enumerate(headers):
        if squash(header) in PERIODS:
            following = headers[position + 1] if position + 1 < len(headers) else ""
            if not re.search(r"year", following, re.I): problems.append(f"{table_number}: period column {header} without an English twin (next is {following!r})")
            continue
        if not english(header):
            problems.append(f"{table_number}: header without English: {header!r}"); continue
        named.append(header)
    names = [camel(english(header)) for header in named]
    # when two columns share their English, the numbers of the Japanese half tell them apart:
    # 3人 Persons and 4人 Persons become 3Persons and 4Persons
    twice = {name for name in names if names.count(name) > 1 or name in RESERVED}
    names = [camel(english(header, True)) if name in twice else name for header, name in zip(named, names)]
    for position, name in enumerate(names):
        if names.count(name) > 1 or name in RESERVED:
            problems.append(f"{table_number}: name {name} twice ({named[position]!r})"); names[position] = name + str(position)
    columns = []
    for header, name in zip(named, names):
        kind = kind_of([r.get(header) for r in hits])
        if kind == "String":
            texts = sorted({squash(str(r.get(header))) for r in hits if number(r.get(header)) is None and squash(str(r.get(header) or "")) not in EMPTY})
            problems.append(f"{table_number}: {name} is text because of {texts[:6]}")
        if not re.fullmatch(r"[_A-Za-z][_0-9A-Za-z]*", name):
            problems.append(f"{table_number}: {name} is not a GraphQL name")
        if kind == "Float" and all(number(r.get(header)) is None or float(number(r.get(header))).is_integer() for r in hits):
            problems.append(f"{table_number}: {name} passes the range of Int")
        columns.append({"name": name, "header": header, "type": kind})
    has_mark = "マーク Mark" in hits[0]
    type_name = field[0].upper() + field[1:]
    operations.append({"field": field, "apiId": api, "table": table_number, "title": english_title, "japaneseTitle": japanese_title, "mark": has_mark, "columns": columns})
    listed = ", ".join(c["name"] for c in columns[:6]) + (" and more" if len(columns) > 6 else "")
    sdl.append((field, type_name, table_number, english_title, japanese_title, columns, has_mark, listed, len(hits)))

if problems:
    print("\n".join(problems))
print(f"{len(operations)} tables, {sum(len(o['columns']) for o in operations)} columns")
if CHECK:
    for o in operations:
        print(f"\n{o['table']} {o['field']} ({len(o['columns'])}): " + ", ".join(f"{c['name']}:{c['type'][0]}" for c in o["columns"]))
    sys.exit(0)

# the schema
out = ['''# The Tokyo Statistical Yearbook of Reiwa 6 (2024): its tables with a row for each ward of Tokyo.
# The Bureau of General Affairs of the Tokyo Metropolitan Government publishes each table of the
# yearbook as an API of its own in the Tokyo open data catalogue, under CC BY. They come from the
# same API as the dog registrations, and the header of tokyo-open-data.graphqls describes how that
# API is queried.
#
# This file is generated. tools/tokyo-yearbook/generate.py wrote it from the answers of the tables,
# together with src/main/resources/tokyo-yearbook/tables.json, which holds the id of each table and
# the column behind each field. TokyoYearbookFetcher serves every field below from that file.
#
# How a table becomes a field:
#
# - The tables share their first columns: 地域コード, the code of the district, 地域, its name, and
#   District, its name in English, such as Chiyoda-ku. They are the fields code, japaneseName and
#   district of every row. kind says whether a row is a ward, a city, a town or a village, or
#   AREA for a sum such as Tokyo-to or All ku.
# - A header is Japanese and English in one, and a header with several levels joins them with ／,
#   such as 公衆浴場 Public baths／総数 Total. The field takes its name from the English words,
#   publicBathsTotal, and the header is its description.
# - A column is Int when every cell is a whole number and Float when a cell has decimals. A cell
#   without a number, such as - or …, is null.
# - The API returns the numbers without their units, and the titles in Japanese. The title in
#   English in each description is a translation made for this project. For an area, a length or
#   an amount of money, the printed yearbook at https://www.toukei.metro.tokyo.lg.jp names the unit.

"The kind of a row in a table of the Tokyo Statistical Yearbook."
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

extend type Query {
''']
for field, type_name, table_number, english_title, japanese_title, columns, has_mark, listed, rows in sdl:
    out.append(f'''	"""
	{english_title}. Table {table_number} of the Tokyo Statistical Yearbook of 2024, {japanese_title}, with a
	row for each district of Tokyo. Each row has code, district, japaneseName and kind, and the columns of the
	table, such as {listed}.
	kind keeps the rows of one kind: WARD for the 23 wards, CITY, TOWN or VILLAGE, or AREA for the sums such
	as Tokyo-to and All ku. Without kind the list holds the wards, cities, towns and villages and leaves the
	sums out. district keeps one district by its name, such as Shibuya-ku, 渋谷区 or Tokyo-to.
	sortBy takes the name of a field of the row, and order is ASC for the lowest first or DESC for the highest
	first: kind: WARD, sortBy: "{columns[0]["name"]}", order: DESC, limit: 3 returns the three wards with the highest
	{columns[0]["name"]}. Without sortBy the rows keep the order of the table. limit is the number of rows to return,
	and without it the list holds all rows.
	"""
	{field}(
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
''')
out.append("}\n")
for field, type_name, table_number, english_title, japanese_title, columns, has_mark, listed, rows in sdl:
    out.append(f'"One row of table {table_number} of the Tokyo Statistical Yearbook of 2024: {english_title[0].lower() + english_title[1:]}."\ntype {type_name} {{')
    out.append('	"The code of the district, such as 13113 for Shibuya-ku. The wards are 13101 to 13123."\n	code: Int')
    out.append('	"The name of the district in English, as the yearbook prints it, such as Shibuya-ku."\n	district: String')
    out.append('	"The name of the district in Japanese, such as 渋谷区."\n	japaneseName: String')
    out.append('	"Whether the row is a ward, a city, a town, a village or a sum of several districts."\n	kind: TokyoDistrictKind!')
    if has_mark:
        out.append('	"A mark the yearbook puts on a row to point to a note."\n	mark: String')
    for c in columns:
        # a header can hold quotation marks, as in 畳小売業 "Tatami" mat stores
        description = " ".join(c["header"].split()).replace("\\", "\\\\").replace('"', '\\"')
        out.append(f'	"{description}"\n	{c["name"]}: {c["type"]}')
    out.append("}\n")
open(os.path.join(ROOT, "src/main/resources/graphql/tokyo-yearbook.graphqls"), "w").write("\n".join(out))

# the table of operations
os.makedirs(os.path.join(ROOT, "src/main/resources/tokyo-yearbook"), exist_ok=True)
json.dump({"tables": operations}, open(os.path.join(ROOT, "src/main/resources/tokyo-yearbook/tables.json"), "w"), ensure_ascii=False, indent=1)

# the recordings and their mappings
files = os.path.join(ROOT, "src/main/resources/mock-upstreams/__files/tokyo-yearbook")
os.makedirs(files, exist_ok=True)
mappings = []
for o in operations:
    target = os.path.join(files, o["field"] + ".json")
    if os.path.abspath(recordings[o["field"]]) != os.path.abspath(target):
        shutil.copy(recordings[o["field"]], target)
    mappings.append({"name": f"Tokyo Statistical Yearbook 2024, table {o['table']}: {o['title']}", "priority": 2,
        "request": {"method": "POST", "urlPath": f"/tokyo-open-data/api/{o['apiId']}/json", "headers": {"Content-Type": {"contains": "application/json"}}, "bodyPatterns": [{"equalToJson": "{}"}]},
        "response": {"status": 200, "headers": {"Content-Type": "application/json"}, "bodyFileName": f"tokyo-yearbook/{o['field']}.json"},
        "metadata": {"description": f"Recorded from POST https://service.api.metro.tokyo.lg.jp/api/{o['apiId']}/json?limit=1000 with the body {{}}, on 27 November 2026: all rows of the table"}})
json.dump({"mappings": mappings}, open(os.path.join(ROOT, "src/main/resources/mock-upstreams/mappings/tokyo-yearbook.json"), "w"), ensure_ascii=False, indent=1)
print("written")
