"""Reads the titles of the tables of the Tokyo Statistical Yearbook of 2024 from its chapter pages, in
English and in Japanese, and writes them to titles.json.

    python3 titles.py

The catalogue has the title of a table in Japanese alone. The yearbook lists each table on a page for
its chapter in both languages, at https://www.toukei.metro.tokyo.lg.jp/tnenkan/tn-eindex.htm, with a
link to its CSV file. The name of that file is the key of a table here: 190700 is table 19-7, 020703 is
part (3) of table 2-7, and 17181a is part a of part (1) of table 17-18.
"""
import html, json, os, re, time, unicodedata, urllib.request

PAGE = "https://www.toukei.metro.tokyo.lg.jp/tnenkan/2024/tn24q3{language}0{chapter:02d}.htm"

def entries(page):
    """The tables of one chapter page: the key of each table and its title, from the table down to the part."""
    tables, path = {}, []
    for row in re.findall(r"<tr[^>]*>(.*?)</tr>", page, flags=re.S):
        cells = re.findall(r"<td[^>]*>(.*?)</td>", row, flags=re.S)
        if not cells:
            continue
        text = html.unescape(re.sub(r"<[^>]+>", "", cells[0])).replace("\xa0", " ").strip(" 　\t\r\n")
        if not text:
            continue
        plain = unicodedata.normalize("NFKC", text)
        # a table starts with its number, a part with (1), and a part of a part with a letter
        depth = 0 if re.match(r"\d+-\d+", plain) else 1 if re.match(r"\(\d+\)", plain) else 2
        path = [step for step in path if step[0] < depth] + [(depth, " ".join(text.split()))]
        link = re.search(r'href="[^"]*/tn24qv(\w+)\.csv"', row)
        if link:
            tables[link.group(1)] = [step[1] for step in path]
    return tables

def read(language, chapter):
    request = urllib.request.Request(PAGE.format(language=language, chapter=chapter), headers={"User-Agent": "Mozilla/5.0"})
    return entries(urllib.request.urlopen(request, timeout=60).read().decode("utf-8", "replace"))

if __name__ == "__main__":
    english, japanese = {}, {}
    for chapter in range(1, 23):
        english.update(read("e", chapter)); japanese.update(read("i", chapter)); time.sleep(0.5)
    assert set(english) == set(japanese), "the two languages list different tables"
    titles = {key: {"english": english[key], "japanese": japanese[key]} for key in sorted(english)}
    target = os.path.join(os.path.dirname(os.path.abspath(__file__)), "titles.json")
    json.dump(titles, open(target, "w"), ensure_ascii=False, indent=1)
    print(len(titles), "tables")
