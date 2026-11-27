"""Compares every cell that the GraphQL fields return with the recorded answers of the tables.

    python3 verify.py <project root> <GraphQL URL of the application in the mock profile>
"""
import json, re, sys, unicodedata, urllib.request
ROOT, URL = sys.argv[1], sys.argv[2]


def squash(text):
    return re.sub(r"[\s　]+", "", text)


def expected(cell, kind):
    if kind == "String":
        return None if cell is None or str(cell).strip() == "" else str(cell).strip()
    if isinstance(cell, (int, float)) and not isinstance(cell, bool):
        return int(cell) if kind == "Int" else float(cell)
    if isinstance(cell, str):
        text = re.sub(r"^\d\)", "", squash(unicodedata.normalize("NFKC", cell))).replace(",", "")
        if re.fullmatch(r"-?\d+", text):
            return int(text) if kind == "Int" else float(text)
        if re.fullmatch(r"-?\d+\.\d+", text):
            return float(text)
    return None


def query(document):
    request = urllib.request.Request(URL, data=json.dumps({"query": document}).encode(), headers={"Content-Type": "application/json"})
    answer = json.loads(urllib.request.urlopen(request, timeout=120).read())
    if answer.get("errors"):
        raise SystemExit(f"errors: {answer['errors'][:2]}")
    return answer["data"]


tables = json.load(open(f"{ROOT}/src/main/resources/tokyo-yearbook/tables.json"))["tables"]
cells = rows_checked = differences = 0
for table in tables:
    recorded = json.load(open(f"{ROOT}/src/main/resources/mock-upstreams/__files/tokyo-yearbook/{table['field']}.json"))["hits"]
    columns = " ".join(c["name"] for c in table["columns"])
    if table["shape"] == "district":
        selection = "code district japaneseName kind " + columns
        data = query(f"{{ districts: {table['field']} {{ {selection} }} areas: {table['field']}(kind: AREA) {{ {selection} }} }}")
        returned = data["districts"] + data["areas"]
        key_of_row = lambda row: (row["code"], row["japaneseName"])
        # a row without a name, such as a blank line of the table, has null in both
        key_of_record = lambda record: (expected(record.get("地域コード"), "Int"), squash(str(record.get("地域") or "")) or None)
    else:
        returned = query(f"{{ rows: {table['field']} {{ row {columns} }} }}")["rows"]
        key_of_row = lambda row: row["row"]
        key_of_record = lambda record: record["row"]
    if len(returned) != len(recorded):
        print(f"{table['table']}: {len(returned)} rows returned, {len(recorded)} recorded"); differences += 1
    by_key = {}
    for row in returned:
        by_key.setdefault(key_of_row(row), []).append(row)
    for record in recorded:
        candidates = by_key.get(key_of_record(record), [])
        if not candidates:
            print(f"{table['table']}: row {key_of_record(record)} is missing"); differences += 1; continue
        row = candidates.pop(0); rows_checked += 1
        for column in table["columns"]:
            want, got = expected(record.get(column["header"]), column["type"]), row[column["name"]]
            cells += 1
            if want != got and not (isinstance(want, float) and got is not None and abs(want - got) < 1e-9):
                differences += 1
                if differences < 15:
                    print(f"{table['table']} {key_of_record(record)} {column['name']}: recorded {record.get(column['header'])!r}, returned {got!r}")
print(f"{len(tables)} tables, {rows_checked} rows, {cells} cells compared, {differences} differences")
