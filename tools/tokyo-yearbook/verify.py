"""Compares every cell that the GraphQL fields return with the recorded answers of the tables.

    python3 verify.py <project root> <GraphQL URL of the application in the mock profile>
"""
import json, re, sys, unicodedata, urllib.request
ROOT, URL = sys.argv[1], sys.argv[2]
EMPTY = {"", "-", "－", "―", "…", "X", "x", "Ｘ", "*", "＊"}

def squash(text): return re.sub(r"[\s　]+", "", text)

def expected(cell, kind):
    if kind == "String":
        return None if cell is None or str(cell).strip() == "" else str(cell).strip()
    if isinstance(cell, (int, float)) and not isinstance(cell, bool):
        return int(cell) if kind == "Int" else float(cell)
    if isinstance(cell, str):
        text = re.sub(r"^\d\)", "", squash(unicodedata.normalize("NFKC", cell))).replace(",", "")
        if re.fullmatch(r"-?\d+", text): return int(text) if kind == "Int" else float(text)
        if re.fullmatch(r"-?\d+\.\d+", text): return float(text)
    return None

def query(document):
    request = urllib.request.Request(URL, data=json.dumps({"query": document}).encode(), headers={"Content-Type": "application/json"})
    answer = json.loads(urllib.request.urlopen(request, timeout=120).read())
    if answer.get("errors"): raise SystemExit(f"errors: {answer['errors'][:2]}")
    return answer["data"]

tables = json.load(open(f"{ROOT}/src/main/resources/tokyo-yearbook/tables.json"))["tables"]
cells = rows_checked = mismatches = 0
for table in tables:
    recorded = json.load(open(f"{ROOT}/src/main/resources/mock-upstreams/__files/tokyo-yearbook/{table['field']}.json"))["hits"]
    selection = "code district japaneseName kind " + " ".join(c["name"] for c in table["columns"])
    data = query(f"{{ districts: {table['field']} {{ {selection} }} areas: {table['field']}(kind: AREA) {{ {selection} }} wards: {table['field']}(kind: WARD) {{ code }} }}")
    if len(data["wards"]) != 23:
        print(f"{table['table']}: {len(data['wards'])} wards"); mismatches += 1
    returned = data["districts"] + data["areas"]
    if len(returned) != len(recorded):
        print(f"{table['table']}: {len(returned)} rows returned, {len(recorded)} recorded"); mismatches += 1
    by_key = {}
    for row in returned:
        by_key.setdefault((row["code"], row["japaneseName"]), []).append(row)
    for record in recorded:
        key = (expected(record.get("地域コード"), "Int"), squash(str(record.get("地域"))))
        candidates = by_key.get(key, [])
        if not candidates:
            print(f"{table['table']}: row {key} is missing"); mismatches += 1; continue
        row = candidates.pop(0); rows_checked += 1
        for column in table["columns"]:
            want, got = expected(record.get(column["header"]), column["type"]), row[column["name"]]
            cells += 1
            if want != got and not (isinstance(want, float) and got is not None and abs(want - got) < 1e-9):
                mismatches += 1
                if mismatches < 15: print(f"{table['table']} {key} {column['name']}: recorded {record.get(column['header'])!r}, returned {got!r}")
print(f"{len(tables)} tables, {rows_checked} rows, {cells} cells compared, {mismatches} differences")
