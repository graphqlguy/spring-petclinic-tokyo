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
| [`checkpoint-05-large-schema`](../../tree/checkpoint-05-large-schema) | A large schema: 68 more query fields over tables of the open data catalogue of the Tokyo Metropolitan Government, read over REST. 15 are written by hand, about the dogs, animal welfare, animal hospitals and zoos of Tokyo, and 53 are generated from the tables of the Tokyo Statistical Yearbook that have a row for each ward. A mock mode answers from recorded responses |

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

On this branch the schema reads public data next to the clinic's own data, from services that are run from Japan. It has 74 query fields: the clinic's 6, one of which is deprecated, and 68 that read tables of the open data catalogue of the Tokyo Metropolitan Government. With the clinic's 5 mutations that makes 79 root fields. The catalogue serves each table as an API of its own, and the schema has one file for each group of tables in `src/main/resources/graphql`:

| File | What it reads | Who publishes it | Root fields |
| --- | --- | --- | --- |
| `tokyo-open-data.graphqls` | The registered dogs and the rabies vaccinations of Tokyo's 62 municipalities, for the fiscal years 2004 to 2022 | Tokyo's Bureau of Public Health | 3 |
| `tokyo-animal-welfare.graphqls` | The animals that Tokyo's Animal Care and Consultation Center took in from 1980 to 2021, the animal welfare promoters of each municipality, and the offices to call about a lost dog or cat | Tokyo's Bureau of Public Health | 3 |
| `tokyo-municipal-animals.graphqls` | The animal hospitals that work with Machida City, the registered dogs and the dog bites of Fuchu City, the registered dogs and the dead animals of Taito City, and the rabies vaccinations of Komae City | The four cities | 6 |
| `tokyo-zoos.graphqls` | The animals of Ueno Zoological Gardens and Tama Zoological Park by class, and the visitors of four zoos, from the Tokyo Statistical Yearbook of 2024 | Tokyo's Bureau of General Affairs | 3 |
| `tokyo-yearbook.graphqls` | 53 tables of the Tokyo Statistical Yearbook of 2024 with a row for each ward, city, town and village: population, housing, roads, cars, post offices, parks, nurseries, hospitals, restaurants and shops, baths and salons, garbage, fires, ambulance calls, land prices and taxes | Tokyo's Bureau of General Affairs | 53 |

The package `tokyo` holds the code. `TokyoOpenDataApi` is the HTTP interface that calls the service. The first four files are written by hand: `TokyoTable` lists the id of each of their tables, and one controller for each file maps the rows to the types of the schema. Pages count from 0 in the two fields that take `page` and `size`, as they do for the clinic's owners. The fifth file is generated, and the next section describes it.

### The generated fields of the yearbook

The Tokyo Statistical Yearbook of 2024 is 295 tables in the catalogue, one API each, and 53 of them have a row for each of the 23 wards. These 53 share their first columns: the code of the district, its name, and its name in English, such as `Chiyoda-ku`. Their other headers are Japanese and English in one, such as `公衆浴場 Public baths／総数 Total`. That is enough to write a field for each table without a person naming its columns:

- **A generator wrote the schema.** [`tools/tokyo-yearbook/generate.py`](tools/tokyo-yearbook/generate.py) reads the answer of each table and writes `tokyo-yearbook.graphqls`, with one field and one type for each table and 877 columns in all. A column takes its name from the English words of its header, `publicBathsTotal`, and the header is its description. `tables.py` next to it holds the name of each field and an English title, which is a translation made for this project, because the catalogue has the titles in Japanese.
- **One fetcher serves all 53 fields.** The generator also writes `src/main/resources/tokyo-yearbook/tables.json`, with the id of each table and the header behind each field. `TokyoYearbookFetcher` reads a table with the request every table of the catalogue takes, and returns its rows under the names of the schema.
- **Every field takes the same arguments.** `kind` keeps the wards, the cities, the towns or the villages, or the sums such as `Tokyo-to` and `All ku`, which a list leaves out without it. `district` keeps one district. `sortBy` takes the name of a field of the row, `order` is `ASC` or `DESC`, and `limit` cuts the list, so one query answers "which ward has the most":

```graphql
{
  tokyoHygieneBusinessesByDistrict(kind: WARD, sortBy: "publicBathsTotal", order: DESC, limit: 3) {
    district
    publicBathsTotal
  }
}
```

- **A script checks every cell.** With the application running in the `mock` profile, `python3 tools/tokyo-yearbook/verify.py . http://localhost:8080/graphql` asks each field for all of its rows and compares them with the recorded tables. On 27 November 2026 it compared 54,524 cells of 3,234 rows and all of them matched.

What the generator cannot know:

- **The units.** The API returns numbers without units. Many headers name theirs, such as `Area (km2)` or `Inhabitant tax／Total (millions yen)`, and those end up in the field names. For the others, the yearbook at https://www.toukei.metro.tokyo.lg.jp prints the unit above the table. Counts, such as shops or fires, are safe to read as they are.
- **The notes.** The yearbook explains its marks and footnotes under each table, and the API returns the mark alone, in the field `mark`.
- **Long names.** A header with four levels becomes a long field name, and 28 of the 877 names pass 70 characters.

### How the Tokyo service is queried

The open data API of the Tokyo Metropolitan Government differs from most REST services, so `TokyoOpenDataApi` and the header of `tokyo-open-data.graphqls` describe it, and this is the short version:

- **A read is a `POST`.** The application sends `POST /api/{apiId}/json?limit=1000` with the body `{}`. A `GET` answers `405`, and a request without a JSON body answers `415`.
- **The search travels in the body.** The filters, the columns to return and the sort order are JSON, and only `limit` and `offset` are query parameters. `limit` is 100 when it is left out, and 1000 at most.
- **An error has an empty body.** `400` covers a column the table does not have and a limit above 1000, and the answer does not say which.
- **Each table is an API of its own**, with an id in the path. `petclinic.upstream.tokyo-open-data.dog-registrations-api` in `application.properties` holds the id of the dog registrations.
- **The table is a spreadsheet with Japanese headers.** It has one row for each municipality and two columns for each fiscal year, named by the Japanese calendar: `R4登録頭数` holds the registered dogs of Reiwa 4, which is 2022. GraphQL names take ASCII letters, digits and underscores, so the schema has one `TokyoDogRegistration` for each municipality and year in place of those columns.
- **The municipalities are named in Japanese.** The schema adds a name in Latin letters, such as `Setagaya-ku`, and its arguments take either. `Toshima` alone is refused, because a ward and a village share that name.

The table has 62 rows, so every field reads all of them with one request, and the application filters, sorts and pages in memory. One recorded answer then serves every question in the `mock` profile.

The fields can be null. When the service cannot be reached, its field answers null with an error that names the service, and the clinic's fields in the same query keep their answers.

### What the tables look like

The tables started as spreadsheets of different offices, and the API returns their cells as it found them. `TokyoCells` reads them, and the header of each schema file says what its tables needed:

- **A count can be text.** The animal center writes `13,396`, and Fuchu City writes `…` where a number is missing. The schema returns `13396` and `null`.
- **A fiscal year comes in three forms.** `2022`, `4` next to a column with `2022`, or `令和 3年度`, which is 2021. `平成元年度` is the first year of Heisei, 1989.
- **A header of the yearbook is a path in two languages**, such as `入園人員 Number of visitors／有料 Paid／総数 Total`, and its spacing differs from table to table. The application finds a column by the end of its header.
- **Coordinates can be swapped.** In one list of Machida City, 27 of the 84 animal hospitals have the latitude in the column of the longitude. They are the hospitals outside Machida. The application puts the two values back.
- **A dataset can hold tables of another topic.** The dataset about lost pets has six tables, and five of them are about child care. The schema reads the one with the offices to call.
- **Two tables can count the same thing.** Fuchu, Taito and Komae publish their own dog numbers, and the table of the Tokyo Metropolitan Government has all 62 municipalities. The field descriptions name `tokyoDogRegistrations` as the field to compare municipalities with.

At its first start on this branch, GATool embeds 1,322 schema coordinates, which took 16 seconds in one run on a Mac. One `searchSchema` call returns up to 5,000 tokens of results.

## Without wifi

Start the backend with the `mock` profile:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=mock
```

A [WireMock](https://wiremock.org) server inside the application then answers in place of the Tokyo service, on port 9091, from the 70 answers recorded in `src/main/resources/mock-upstreams`: the dog registrations on 23 November 2026 and the other 69 tables on 27 November 2026. Each recording holds all rows of its table, so it serves every question about them. [`SOURCES.md`](src/main/resources/mock-upstreams/SOURCES.md) in that folder credits the publishers and names the reuse terms. The tests start the application with this profile, so they run without the internet.

## Questions to ask

Ask them in the frontend's chat panel, or in an MCP client connected to `/mcp`. The results were read from the live service through `executeGraphql`, on 23 November 2026 for the first four questions about dogs and on 27 November 2026 for the others. A live answer can differ today.

The answers depend on the chat model. Each question was asked twice against the live service:

- **`qwen3.6:27b`, the default,** answered the first four questions correctly in all eight runs on 23 November 2026. On 27 November 2026, with the 12 new fields in the schema, it answered the seven questions about the new tables and the first question correctly in all 16 runs, in 18 to 43 seconds. In one of them the answer started with a sentence of the model's deliberation ("None of the tools provided a specific ward name directly, but...") before the right figures.
- **`qwen3.6:27b` and the yearbook,** on 27 November 2026, with the 53 generated fields in the schema: it answered the nine questions about the wards and the first question about dogs correctly in all 20 runs, in 18 to 52 seconds, with a median of 27. Each answer named the Tokyo Statistical Yearbook as its source, and several named the number of the table.
- **`qwen3:8b`** was stopped after five runs. Two were right, one gave 78.5% as the vaccination share of Setagaya-ku, and two were still without an answer after 10 minutes.

The questions about the wards, from the Tokyo Statistical Yearbook of 2024, each with the answer the service gave:

- **Which ward has the most public baths?** Taito-ku, 226.
- **Which ward has the most beauty salons?** Shibuya-ku, 3,437.
- **Which ward has the most restaurants?** Minato-ku, 15,939 eateries.
- **Which ward has the most convenience stores, and which has the fewest?** Minato-ku has 472, and Arakawa-ku has 102.
- **Which ward has the most cinemas?** Shinjuku-ku, 53.
- **Which ward has the most parks?** Nerima-ku, 704.
- **Which ward has the most tofu makers?** Adachi-ku, 18.
- **Which ward has the most registered cars?** Setagaya-ku, 189,118 registered motor vehicles.
- **Which ward had the most fires?** Ota-ku, 258 in 2024.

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
