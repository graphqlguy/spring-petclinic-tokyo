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
| [`checkpoint-05-large-schema`](../../tree/checkpoint-05-large-schema) | A large schema: public data on animals from Tokyo, Europe and worldwide services, read over REST, OData and SOAP, and a mock mode that answers from recorded responses |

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

`spring.ai.ollama.chat.model` in `src/main/resources/application.properties` names the chat model, so another model that calls tools works as well. `qwen3.6:27b` takes about 16 GB of memory while it runs. With less memory, pull `qwen3:8b` (5.2 GB) with `ollama pull qwen3:8b` and switch the two model lines in that file. In our runs on `checkpoint-05-large-schema`, `qwen3.6:27b` answered 12 of 12 demo questions correctly and `qwen3:8b` answered 8.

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

## The public services

On this branch the schema grows from the clinic's 5 query fields to 294. The other 289 read eleven public services, and each service has a schema file of its own in `src/main/resources/graphql`:

| File | What it reads | Who runs it | Read over | Root fields |
| --- | --- | --- | --- | --- |
| `tokyo-open-data.graphqls` | The registered dogs and the rabies vaccinations of Tokyo's 62 municipalities, for the fiscal years 2004 to 2022 | The Tokyo Metropolitan Government | REST | 3 |
| `gbif.graphqls` | The names and classification of species, their occurrences, and the datasets and collections behind them | GBIF, the Global Biodiversity Information Facility | REST | 226 |
| `rasff.graphqls` | Notifications about risks found in food, feed and pet food | RASFF, the EU's Rapid Alert System for Food and Feed | REST | 12 |
| `cbs.graphqls` | Dutch statistics, such as pet prices and farm animals | CBS, Statistics Netherlands | OData | 11 |
| `luchtmeetnet.graphqls` | The air quality of the Netherlands | Luchtmeetnet | REST | 9 |
| `naturalis.graphqls` | Species and museum specimens | Naturalis Biodiversity Center | REST | 8 |
| `amsterdam-signals.graphqls` | The reports of Amsterdam residents about public space, such as loose dogs | The City of Amsterdam | REST | 6 |
| `inaturalist.graphqls` | The animals seen in a place | iNaturalist | REST | 6 |
| `eu-feed-additives.graphqls` | The EU register of feed additives | The European Commission | REST | 3 |
| `europepmc.graphqls` | Veterinary research papers | Europe PMC | SOAP | 3 |
| `openfda.graphqls` | Adverse reactions to veterinary medicines | openFDA | REST | 2 |

GBIF's 226 fields are generated from its OpenAPI documents, and one fetcher serves them all from the operation table in `src/main/resources/gbif/operations.json`. The other services are written by hand, each in a package of its own. Pages count from 0 in the fields that take `page` and `size`, as they do for the clinic's owners.

### How the Tokyo service is queried

The open data API of the Tokyo Metropolitan Government differs from the other REST services here, so `TokyoOpenDataApi` and the header of `tokyo-open-data.graphqls` describe it, and this is the short version:

- **A read is a `POST`.** The application sends `POST /api/{apiId}/json?limit=1000` with the body `{}`. A `GET` answers `405`, and a request without a JSON body answers `415`.
- **The search travels in the body.** The filters, the columns to return and the sort order are JSON, and only `limit` and `offset` are query parameters. `limit` is 100 when it is left out, and 1000 at most.
- **An error has an empty body.** `400` covers a column the table does not have and a limit above 1000, and the answer does not say which.
- **Each table is an API of its own**, with an id in the path. `petclinic.upstream.tokyo-open-data.dog-registrations-api` in `application.properties` holds the id of the dog registrations.
- **The table is a spreadsheet with Japanese headers.** It has one row for each municipality and two columns for each fiscal year, named by the Japanese calendar: `R4登録頭数` holds the registered dogs of Reiwa 4, which is 2022. GraphQL names take ASCII letters, digits and underscores, so the schema has one `TokyoDogRegistration` for each municipality and year in place of those columns.
- **The municipalities are named in Japanese.** The schema adds a name in Latin letters, such as `Setagaya-ku`, and its arguments take either. `Toshima` alone is refused, because a ward and a village share that name.

The table has 62 rows, so every field reads all of them with one request, and the application filters, sorts and pages in memory. One recorded answer then serves every question in the `mock` profile.

At its first start on this branch, GATool embeds 2,625 schema coordinates, which took 30 seconds in one run on a Mac. One `searchSchema` call returns up to 5,000 tokens of results.

## Without wifi

Start the backend with the `mock` profile:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=mock
```

A [WireMock](https://wiremock.org) server inside the application then answers in place of the eleven services, on port 9091, from the 304 answers recorded in `src/main/resources/mock-upstreams`. [`SOURCES.md`](src/main/resources/mock-upstreams/SOURCES.md) in that folder credits the eleven services and names their reuse terms. The profile also sets the application's clock to 15 November 2026 at 17:00 UTC, the time of the newest recordings, so the assistant takes that day as today. The Tokyo answer was recorded on 23 November 2026, and its yearly figures do not depend on the clock. The tests start the application with this profile, so they run without the internet.

## Questions to ask

Ask them in the frontend's chat panel, or in an MCP client connected to `/mcp`. The results were read from the live services through `executeGraphql` on 15 November 2026, and those about Tokyo on 23 November 2026. A live answer can differ today.

The answers depend on the chat model. On 16 November 2026 each of the six questions that follow the ones about Tokyo was asked twice against the live services: `qwen3.6:27b`, the default, answered all twelve correctly, and `qwen3:8b` answered eight, with three of its six CBS answers and one about the research papers wrong.

- **Which Tokyo ward has the most registered dogs, and what share of them is vaccinated against rabies?** Setagaya-ku, with 42,475 registered dogs in fiscal 2022, of which 30,560 (71.9%) were vaccinated.
- **How many dogs are registered in all of Tokyo, and how has that changed since 2004?** 543,727 in fiscal 2022, up from 393,333 in fiscal 2004.
- **In which of the 23 wards of Tokyo is the rabies vaccination rate the lowest?** Chiyoda-ku, at 44.5% in fiscal 2022.
- **How many dogs were registered in Shibuya in 2010 and in 2022?** 8,169 and 11,370.
- **What is the share of household spending that goes to pets in the Netherlands?** About 1.2% in 2026, which is 0.87% for pets and pet products plus 0.33% for veterinary services (CBS table 86144ENG, the HICP). The CPI table 86141ENG gives 0.74% and 0.27%, about 1.0%, so the answer depends on the table the model picks.
- **Did veterinary care get more expensive in the Netherlands over the past year?** Up 5.5% in October 2026 against October 2025. October is the latest month CBS has.
- **Did veterinary care or pet products get more expensive in the Netherlands in 2026?** Veterinary care. In October 2026 it was up 5.5% on a year before, and pets and pet products were up 1.0%. In every month of 2026 veterinary care was up between 5.5% and 6.6%, and pets and pet products changed between -0.8% and 3.7%.
- **Where in Amsterdam did residents report loose or aggressive dogs?** 16 reports on the city's public map, each with its coordinates and the time it was made. The newest is from 15 November 2026. The city adds and closes reports during the day, so the number changes.
- **Is taurine authorised in the food of cats and dogs in the EU, and until when?** Yes, for Canidae, Felidae, Mustelidae and carnivorous fish, until 19 August 2036 (Regulation (EU) 2026/1859). The earlier authorisation of 2015 is being phased out and ends on 19 August 2028.
- **How many research papers are there about parvovirus vaccines for dogs, and which is the newest?** 2,734 papers for the search "canine parvovirus vaccine". The newest is "Canine parvovirus in Africa: Explaining persistent disease despite vaccination." in Vet Anim Sci, 5 September 2026. The count depends on the words the model searches for.

The questions about CBS take complex inputs, filters and comparisons.

The four questions about Tokyo were asked on 23 November 2026 against the live service, the first one twice, and `qwen3.6:27b` answered all of them correctly. Before the description of `tokyoDogRegistrations` said that pages count from 0, the model asked for `page: 1, size: 1` and named Ota-ku, the ward with the second most dogs.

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
