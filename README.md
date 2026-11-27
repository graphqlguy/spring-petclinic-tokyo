# Spring Petclinic for agents: the JJUG CCC 2026 Fall demo

The demo project of a talk at **JJUG CCC 2026 Fall**, presented by **Željko Kozina**. It turns [Spring Petclinic](https://github.com/spring-projects/spring-petclinic) into a GraphQL API with Spring for GraphQL, and then puts that API in front of AI agents with GATool: as MCP tools, as the tools of an assistant inside the application, and as a schema that an agent explores by itself.

## Branches

The demo is built up on the branches below, and each branch adds to the one before it. `main` is the original Spring Petclinic. `git switch <branch>` moves to a step, and `git diff <branch>` compares your code with it.

| Branch | What it adds |
| --- | --- |
| [`checkpoint-01-graphql-api`](../../tree/checkpoint-01-graphql-api) | A GraphQL API on Spring Petclinic with Spring for GraphQL: queries for owners and vets with paging, filtering and sorting, the pets of an owner and the visits of a pet and of a vet read in batches to avoid the N+1 problem, mutations with input types for the five writes of the clinic, a `Date` scalar, GraphiQL to try them, and a React frontend that uses the API |
| [`checkpoint-02-curated-operations`](../../tree/checkpoint-02-curated-operations) | GATool, which serves the frontend's operation files as MCP tools at `/mcp` |
| [`checkpoint-03-in-app-assistant`](../../tree/checkpoint-03-in-app-assistant) | An assistant in the frontend's chat panel: Spring AI's `ChatClient` on a model in Ollama, with the same operation files as tools inside the application |
| [`checkpoint-04-dynamic-tools`](../../tree/checkpoint-04-dynamic-tools) | GATool's three dynamic tools (`searchSchema`, `introspectType` and `executeGraphql`) in place of the operation files, over MCP and for the assistant, with an embedding model in Ollama to search the schema |
| [`checkpoint-05-large-schema`](../../tree/checkpoint-05-large-schema) | A large schema: 289 more query fields over tables of the open data catalogue of the Tokyo Metropolitan Government, read over REST. 15 are written by hand, about the dogs, animal welfare, animal hospitals and zoos of Tokyo, and 274 are generated from the tables of the Tokyo Statistical Yearbook. A mock mode answers from recorded responses |

## What you need

| Tool | Version | Check with |
| --- | --- | --- |
| JDK | 21 or newer | `java -version` |
| Node.js | 22 or 24, for the frontend and the MCP Inspector | `node -v` |
| [Ollama](https://ollama.com/download), from `checkpoint-03-in-app-assistant` on | tested with 0.40.13 | `ollama list` |

Pull the two models the application uses. The assistant needs the chat model from `checkpoint-03-in-app-assistant` on, and the schema search needs the embedding model from `checkpoint-04-dynamic-tools` on:

```bash
# the chat model of the assistant, 17 GB
ollama pull qwen3.6:27b

# an embedding model tuned for GraphQL schemas, 639 MB, under the name the project uses
ollama pull hf.co/xthor/Qwen3-Embedding-0.6B-GraphQL:Q8_0
ollama cp hf.co/xthor/Qwen3-Embedding-0.6B-GraphQL:Q8_0 qwen3-graphql-embedder
```

`spring.ai.ollama.chat.model` in `src/main/resources/application.properties` names the chat model, so another model that calls tools works as well. `qwen3.6:27b` takes about 16 GB of memory while it runs. With less memory, pull `qwen3:8b` (5.2 GB) with `ollama pull qwen3:8b` and switch the two model lines in that file. In our runs on `checkpoint-05-large-schema`, `qwen3.6:27b` answered the four questions about the dogs of Tokyo correctly in eight of eight runs. `qwen3:8b` got two of five runs right and left two without an answer after 10 minutes, at which point we stopped it.

## Running the backend

```bash
./mvnw spring-boot:run
```

On Windows, use `mvnw.cmd` in place of `./mvnw`.

- The original Petclinic web pages: http://localhost:8080
- GraphiQL: http://localhost:8080/graphiql
- The MCP endpoint, from `checkpoint-02-curated-operations` on: http://localhost:8080/mcp

From `checkpoint-04-dynamic-tools` on, the application embeds the schema with the embedding model at its first start and caches the result, so later starts are faster.

## Running the frontend

Install its packages the first time, then start it:

```bash
cd frontend
npm install    # the first time only
npm run dev
```

Open http://localhost:5173. If you see `sh: vite: command not found`, run `npm install` first.

The frontend reads the backend's schema at startup and shows the pages that the API can serve. From `checkpoint-03-in-app-assistant` on, the chat panel opens the assistant.

## Connecting an MCP client

From `checkpoint-02-curated-operations` on, an MCP client can connect. The MCP Inspector is a browser client for MCP servers:

```bash
npx -y @modelcontextprotocol/inspector@2.9.0
```

Connect it to `http://localhost:8080/mcp` with the Streamable HTTP transport. The endpoint answers without a sign-in, which suits a demo on a laptop.

## Public data from Japan

On this branch the schema reads public data next to the clinic's own data, from services that are run from Japan. It has 295 query fields: the clinic's 6, one of which is deprecated, and 289 that read tables of the open data catalogue of the Tokyo Metropolitan Government. With the clinic's 5 mutations that makes 300 root fields. The catalogue serves each table as an API of its own, and the schema has one file for each group of tables in `src/main/resources/graphql`:

| File | What it reads | Who publishes it | Root fields |
| --- | --- | --- | --- |
| `tokyo-open-data.graphqls` | The registered dogs and the rabies vaccinations of Tokyo's 62 municipalities, for the fiscal years 2004 to 2022 | Tokyo's Bureau of Public Health | 3 |
| `tokyo-animal-welfare.graphqls` | The animals that Tokyo's Animal Care and Consultation Center took in from 1980 to 2021, the animal welfare promoters of each municipality, and the offices to call about a lost dog or cat | Tokyo's Bureau of Public Health | 3 |
| `tokyo-municipal-animals.graphqls` | The animal hospitals that work with Machida City, the registered dogs and the dog bites of Fuchu City, the registered dogs and the dead animals of Taito City, and the rabies vaccinations of Komae City | The four cities | 6 |
| `tokyo-zoos.graphqls` | The animals of Ueno Zoological Gardens and Tama Zoological Park by class, and the visitors of four zoos, from the Tokyo Statistical Yearbook of 2024 | Tokyo's Bureau of General Affairs | 3 |
| `tokyo-yearbook/`, 23 files | 274 tables of the Tokyo Statistical Yearbook of 2024, one file for each chapter: land and climate, population, housing, transport and tourism, communications, water, labour, businesses, farming and fishing, markets, industry, trade, prices, household spending, finance, the economy, education and culture, welfare, health and environment, justice and police, public finance, elections and staff | Tokyo's Bureau of General Affairs | 274 |

The package `tokyo` holds the code. `TokyoOpenDataApi` is the HTTP interface that calls the service. The first four files are written by hand: `TokyoTable` lists the id of each of their tables, and one controller for each file maps the rows to the types of the schema. Pages count from 0 in the two fields that take `page` and `size`, as they do for the clinic's owners. The files in the folder `tokyo-yearbook` are generated, and the next section describes them.

### The generated fields of the yearbook

The Tokyo Statistical Yearbook of 2024 is 295 tables in the catalogue, one API each, and the schema has a field for 274 of them. Their headers are Japanese and English in one, such as `公衆浴場 Public baths／総数 Total`, and the yearbook prints the title of each table in both languages on its own pages. That is enough to write a field for each table without a person naming its columns:

- **A generator wrote the schema.** [`tools/tokyo-yearbook/generate.py`](tools/tokyo-yearbook/generate.py) reads the answer of each table and writes the files in `graphql/tokyo-yearbook`, with one field and one type for each table and 4,485 columns in all. A column takes its name from the English words of its header, `publicBathsTotal`, and the header is its description.
- **The titles are the yearbook's.** `titles.py` reads them from the chapter pages at https://www.toukei.metro.tokyo.lg.jp/tnenkan/tn-eindex.htm into `titles.json`, because the catalogue has them in Japanese alone. A field takes its name from the words of its English title, such as `tokyoClimate`. `tables.py` holds 80 names that were chosen by hand: shorter ones for the tables by district and for the longest titles.
- **One fetcher serves all 274 fields.** The generator also writes `src/main/resources/tokyo-yearbook/tables.json`, with the id of each table and the header behind each field. `TokyoYearbookFetcher` reads a table with the request every table of the catalogue takes, and returns its rows under the names of the schema.
- **67 tables have a row for each district.** They share their first columns: the code of the district, its name, and its name in English, such as `Chiyoda-ku`. Their fields take `kind`, which keeps the wards, the cities, the towns or the villages, or the sums such as `Tokyo-to` and `All ku`, which a list leaves out without it, and `district`, which keeps one district.
- **The other 207 tables are returned row by row**, with the number of each row. Their fields take `search`, which keeps the rows in which a text column contains a text.
- **Every field sorts and cuts its list.** `sortBy` takes the name of a field of the row, `order` is `ASC` or `DESC`, and `limit` is the number of rows, so one query answers "which ward has the most":

```graphql
{
  tokyoHygieneBusinessesByDistrict(kind: WARD, sortBy: "publicBathsTotal", order: DESC, limit: 3) {
    district
    publicBathsTotal
  }
}
```

- **A script checks every cell.** With the application running in the `mock` profile, `python3 tools/tokyo-yearbook/verify.py . http://localhost:8080/graphql` asks each field for all of its rows and compares them with the recorded tables. On 27 November 2026 it compared 145,818 cells of 9,096 rows and all of them matched.

What the generator cannot know:

- **The units.** The API returns numbers without units. Many headers name theirs, such as `Area (km2)` or `Inhabitant tax／Total (millions yen)`, and those end up in the field names. For the others, the yearbook prints the unit above the table. Counts, such as shops or fires, are safe to read as they are.
- **Which rows are sums.** A table by district marks its sums, and a list leaves them out. The other tables mix sums and single rows as the printed table does: the table of the passengers by station starts with rows for all stations, whose station is empty. A query that sorts such a table gets the sums first.
- **The notes.** The yearbook explains its marks and footnotes under each table, and the API returns the mark alone.
- **21 tables are left out.** Six are the tables of the zoos, which `tokyo-zoos.graphqls` reads by hand. The other 15 have a header that cannot be named safely: a column without a header, two columns with the same English, or a header in Japanese alone. The generator lists them when it runs on the answers of all 295 tables, and the recordings in this repository hold the 274 that it kept.

At its first start on this branch, GATool embeds 5,417 schema coordinates, which took 64 seconds in one run on a Mac. It caches them, so later starts are quick. One `searchSchema` call returns up to 5,000 tokens of results.

## Without wifi

Start the backend with the `mock` profile:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=mock
```

A [WireMock](https://wiremock.org) server inside the application then answers in place of the Tokyo service, on port 9091, from the 291 answers recorded in `src/main/resources/mock-upstreams`: the dog registrations on 23 November 2026 and the other 290 tables on 27 November 2026. Each recording holds all rows of its table, so it serves every question about them. [`SOURCES.md`](src/main/resources/mock-upstreams/SOURCES.md) in that folder credits the publishers and names the reuse terms. The tests start the application with this profile, so they run without the internet.

## Questions to ask

Ask them in the frontend's chat panel, or in an MCP client connected to `/mcp`. The results were read from the live service through `executeGraphql`, on 23 November 2026 for the first four questions about dogs and on 27 November 2026 for the others. A live answer can differ today.

The answers depend on the chat model. Each question was asked twice against the live service:

- **`qwen3.6:27b`, the default,** answered the first four questions correctly in all eight runs on 23 November 2026. On 27 November 2026, with the 12 new fields in the schema, it answered the seven questions about the new tables and the first question correctly in all 16 runs, in 18 to 43 seconds. In one of them the answer started with a sentence of the model's deliberation ("None of the tools provided a specific ward name directly, but...") before the right figures.
- **`qwen3.6:27b` and the yearbook,** on 27 November 2026, with the 53 generated fields in the schema: it answered the nine questions about the wards and the first question about dogs correctly in all 20 runs, in 18 to 52 seconds, with a median of 27. Each answer named the Tokyo Statistical Yearbook as its source, and several named the number of the table.
- **`qwen3.6:27b` and all 274 tables,** later on 27 November 2026, with 5,417 schema coordinates to search: the same ten questions and four about the new tables, each twice. 27 of the 28 answers were right, in 19 to 81 seconds, with a median of 34. One run of the question about the JR stations was still without an answer after 180 seconds, at which point it was stopped. For the registered cars both runs gave the passenger cars of Setagaya-ku, 171,807, where the earlier runs gave all its motor vehicles, 189,118: the table has both columns.
- **`qwen3.6:27b` without reasoning,** which is the setting of this branch since 27 November 2026 (`spring.ai.ollama.chat.think=false`): the same 14 questions, each twice. 26 of the 28 answers were right, in 13 to 48 seconds, with a median of 18, where the runs above, with reasoning, had a median of 34. One answer about the convenience stores read the table of shops by kind and counted grocery stores, and in three more runs of that question one did the same. One answer about the JR stations named Shinjuku and then went on deliberating. The runs above were made with `think=true`.
- **`qwen3:8b`** was stopped after five runs. Two were right, one gave 78.5% as the vaccination share of Setagaya-ku, and two were still without an answer after 10 minutes.

The questions about the wards, from the Tokyo Statistical Yearbook of 2024, each with the answer the service gave:

- **Which ward has the most public baths?** Taito-ku, 226.
- **Which ward has the most beauty salons?** Shibuya-ku, 3,437.
- **Which ward has the most restaurants?** Minato-ku, 15,939 eateries.
- **Which ward has the most convenience stores, and which has the fewest?** Minato-ku has 472, and Arakawa-ku has 102.
- **Which ward has the most cinemas?** Shinjuku-ku, 53.
- **Which ward has the most parks?** Nerima-ku, 704.
- **Which ward has the most tofu makers?** Adachi-ku, 18.
- **Which ward has the most registered cars?** Setagaya-ku, with 189,118 registered motor vehicles, of which 171,807 are passenger cars.
- **Which ward had the most fires?** Ota-ku, 258 in 2024.

Four questions about tables without districts:

- **Which JR station in Tokyo has the most boarding passengers?** Shinjuku, with 243,385 on the Yamanote Line in fiscal 2024. The table gives the number without its unit, and it starts with rows for all stations together, which the model has to pass over.
- **What was the hottest month in Tokyo in 2024?** August, with an average temperature of 29.0 °C and an average high of 33.6 °C.
- **How many visitors did the Tokyo National Museum have in fiscal 2024?** 2,563,820.
- **Which police station in Tokyo recorded the most criminal offenses?** Shinjuku Police Station, 3,595.

The questions about animals, each with the answer the service gave:

- **Which Tokyo ward has the most registered dogs, and what share of them is vaccinated against rabies?** Setagaya-ku, with 42,475 registered dogs in fiscal 2022, of which 30,560 (71.9%) were vaccinated.
- **How many dogs are registered in all of Tokyo, and how has that changed since 2004?** 543,727 in fiscal 2022, up from 393,333 in fiscal 2004.
- **In which of the 23 wards of Tokyo is the rabies vaccination rate the lowest?** Chiyoda-ku, at 44.5% in fiscal 2022.
- **How many dogs were registered in Shibuya in 2010 and in 2022?** 8,169 and 11,370.
- **How many animals did Tokyo's Animal Care and Consultation Center take in in fiscal 2021, and how many in 1980?** 421 and 62,815.
- **How many animal hospitals work with Machida City, and how many of them are designated for its subsidies?** 85, of which 51 are designated.
- **How many dog bites were reported in Fuchu City in 2023, and how many of those dogs were vaccinated against rabies?** 12, and 10 of the dogs were vaccinated.
- **Which zoo in Tokyo had the most visitors in fiscal 2024?** Ueno Zoological Gardens, with 3,362,664 visitors.
- **In which month of fiscal 2024 did Ueno Zoo have the most visitors?** May 2024, with 410,234 visitors.
- **Whom do I call if my dog ran away in Hachioji?** The Hachioji City Public Health Center, 042-645-5113.
- **What was the rabies vaccination rate of dogs in Komae City in 2023?** 74.2%.

Before the description of `tokyoDogRegistrations` said that pages count from 0, `qwen3.6:27b` asked for `page: 1, size: 1` and named Ota-ku, the ward with the second most dogs.

## Changing the port

If port 8080 is taken, start the backend on another port:

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8090
```

Then tell the frontend where the backend is:

```bash
PETCLINIC_BACKEND=http://localhost:8090 npm run dev
```

In Windows PowerShell, that is `$env:PETCLINIC_BACKEND="http://localhost:8090"; npm run dev`.

## Sample data

The sample data of Spring Petclinic: 10 owners, 13 pets and 4 visits, each visit with its vet.

## Versions

| Component | Version |
|-----------|---------|
| Java | 21 or newer |
| Spring Boot | 4.1.0 |
| GATool | 0.1.0, from `checkpoint-02-curated-operations` on |
| Maven | 3.9.16, through the Maven wrapper `./mvnw` |
| Node.js | 22 or 24 |
| Frontend | React 19.2.4, Vite 8.0.1, graphql-js 16.13.1 |
| Database | H2, in memory |

## Credits

Built on [Spring Petclinic](https://github.com/spring-projects/spring-petclinic) by the Spring team. See [LICENSE.txt](LICENSE.txt).
