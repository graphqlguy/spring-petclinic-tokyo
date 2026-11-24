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
| [`checkpoint-05-large-schema`](../../tree/checkpoint-05-large-schema) | A large schema: public data on animals from Tokyo and from worldwide services, read over REST and SOAP, and a mock mode that answers from recorded responses |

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

`spring.ai.ollama.chat.model` in `src/main/resources/application.properties` names the chat model, so another model that calls tools works as well. `qwen3.6:27b` takes about 16 GB of memory while it runs. With less memory, pull `qwen3:8b` (5.2 GB) with `ollama pull qwen3:8b` and switch the two model lines in that file. In our runs on `checkpoint-05-large-schema`, `qwen3.6:27b` answered the five questions about Tokyo correctly in ten of ten runs. `qwen3:8b` got two of five runs right and left two without an answer after 10 minutes, at which point we stopped it.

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

On this branch the schema grows from the clinic's 5 query fields to 247. The other 242 read six public services, and each service has a schema file of its own in `src/main/resources/graphql`:

| File | What it reads | Who runs it | Read over | Root fields |
| --- | --- | --- | --- | --- |
| `tokyo-open-data.graphqls` | The registered dogs and the rabies vaccinations of Tokyo's 62 municipalities, for the fiscal years 2004 to 2022 | The Tokyo Metropolitan Government | REST | 3 |
| `photon.graphqls` | Veterinary clinics, dog parks, pet shops and other places of OpenStreetMap, around a point or a named place | komoot, with the data of OpenStreetMap | REST | 2 |
| `gbif.graphqls` | The names and classification of species, their occurrences, and the datasets and collections behind them | GBIF, the Global Biodiversity Information Facility | REST | 226 |
| `inaturalist.graphqls` | The animals seen in a place | iNaturalist | REST | 6 |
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

### How Photon is queried

[Photon](https://photon.komoot.io) is a search engine over the data of OpenStreetMap, and komoot runs a public instance without a key. `PhotonApi` and the header of `photon.graphqls` describe how it differs from the other REST services, and this is the short version:

- **Two endpoints answer two questions.** `GET /api?q=...` searches by text, and `GET /reverse?lat=...&lon=...&radius=...` returns the places around a point, nearest first, with the radius in kilometres. `lat` and `lon` on `/api` move nearby matches up the list and keep the rest of the world in it: on 24 November 2026 a search for "veterinary Shibuya" returned a clinic in Iraq first.
- **A tag of OpenStreetMap selects the kind of place.** `osm_tag=amenity:veterinary` keeps the veterinary clinics, and `leisure:dog_park` the dog parks. A tag that OpenStreetMap does not use answers `200` with an empty list.
- **An answer has 50 places at most, and it does not hold a total.** `limit` is 15 on `/api` and 1 on `/reverse` when it is left out, and a higher value than 50 is lowered without a notice. A list of 50 places can be the start of a longer one.
- **The names come in four languages.** `lang` takes `en`, `de`, `fr` or `default`, which gives the names as they are written locally. `ja` answers `400`, and `default` is the way to Japanese names in Japan, so the schema calls it `local`. With `en`, a place that OpenStreetMap holds without an English name keeps its Japanese name, and one answer mixes both.
- **The answer is GeoJSON, with the longitude first.** Coordinates are `[longitude, latitude]`. The schema has `latitude` and `longitude` as two fields, and it refuses a latitude above 90 with a message that says the two values may be swapped.
- **An answer does not hold a distance.** The application computes `distanceMeters` from the two points.

`photonSearch` reads `/api`, and `photonNearby` reads `/reverse`. Each place also has a `nearby` field, so one GraphQL query finds a place by name and asks what lies around it, which takes two requests over REST:

```graphql
{
  photonSearch(query: "Shibuya Station", countryCode: "JP", limit: 1) {
    name
    nearby(tag: "amenity:veterinary", radiusKm: 1) { name street distanceMeters }
  }
}
```

Each place whose `nearby` a query selects is one more request to Photon, which asks for fair use, so one query can select `nearby` on 5 places. OpenStreetMap is drawn by volunteers and holds a part of the clinics of Tokyo: on 24 November 2026 it had 16 veterinary clinics within 3 km of Shibuya Station, and the list for 2 km around Tokyo Station was empty.

At its first start on this branch, GATool embeds 2,181 schema coordinates, which took 25 seconds in one run on a Mac. One `searchSchema` call returns up to 5,000 tokens of results.

## Without wifi

Start the backend with the `mock` profile:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=mock
```

A [WireMock](https://wiremock.org) server inside the application then answers in place of the six services, on port 9091, from the 250 answers recorded in `src/main/resources/mock-upstreams`. [`SOURCES.md`](src/main/resources/mock-upstreams/SOURCES.md) in that folder credits the six services and names their reuse terms. The profile also sets the application's clock to 15 November 2026 at 17:00 UTC, when the answers of GBIF, openFDA and Europe PMC were recorded. The clock is in Tokyo's time zone, where that moment is 02:00 on 16 November, so the assistant takes 16 November as today. The answers about Tokyo were recorded on 23 November 2026: its dog registrations, and its place and its mammals in iNaturalist. The answers of Photon were recorded on 24 November 2026 around Shibuya Station. With the profile, a search by text finds Shibuya Station whatever the text is, and the places around a point are the veterinary clinics, the dog parks and the pet shops around that station. The tests start the application with this profile, so they run without the internet.

## Questions to ask

Ask them in the frontend's chat panel, or in an MCP client connected to `/mcp`. The results about Tokyo were read from the live services through `executeGraphql` on 23 November 2026, the places of Photon on 24 November 2026, and the one about research papers on 15 November 2026. A live answer can differ today.

The answers depend on the chat model. On 23 November 2026 each question was asked twice against the live services:

- **`qwen3.6:27b`, the default,** answered the five questions about Tokyo correctly in all ten runs. For the research papers it named the paper below in one run, with a count of 1,802. In the other run several of its queries failed, and it reported 100 papers and another newest paper.
- **`qwen3.6:27b` and Photon,** on 24 November 2026: the three questions about places were asked 16 times in all, and every answer named the places below. The log shows one search by text and one request around the found place for each answer. In 10 of the 16 the second request asked for one place more than a round number, which is how the `nearby` field of a place asks, so there the model made both requests with one `executeGraphql` call. In the other 6 the limit was 50, which fits `nearby` and `photonNearby` alike. The model chooses the radius for "near", and with 2 km it listed seven pet shops where 1 km gives three. For a clinic that OpenStreetMap holds under a Japanese name, three of four answers added a reading of their own in Latin letters, such as "Taikoyama" for 代官山, which reads Daikanyama. The assistant's prompt then got a sentence that asks for names as the tool returned them, and six more answers kept the clinic's name as it is.
- **`qwen3:8b`** was stopped after five runs. Two were right, one gave 78.5% as the vaccination share of Setagaya-ku, and two were still without an answer after 10 minutes.

The questions, each with the answer the service gave:

- **Which Tokyo ward has the most registered dogs, and what share of them is vaccinated against rabies?** Setagaya-ku, with 42,475 registered dogs in fiscal 2022, of which 30,560 (71.9%) were vaccinated.
- **How many dogs are registered in all of Tokyo, and how has that changed since 2004?** 543,727 in fiscal 2022, up from 393,333 in fiscal 2004.
- **In which of the 23 wards of Tokyo is the rabies vaccination rate the lowest?** Chiyoda-ku, at 44.5% in fiscal 2022.
- **How many dogs were registered in Shibuya in 2010 and in 2022?** 8,169 and 11,370.
- **Which veterinary clinics are within 1 km of Shibuya Station?** Friends Animal Hospital at 436 m and 代官山動物病院 at 998 m (Photon, with the data of OpenStreetMap).
- **Where is the nearest dog park to Yoyogi Park, and how far is it?** Yoyogi Park Dogrun, 193 m from the point OpenStreetMap gives the park.
- **Which pet shops are near Shibuya Station?** Within 1 km: ベビードール at 260 m, アオヤマケンネル at 736 m and Fukuro Cafe Hoot Hoot at 747 m.
- **Which mammals were seen most often in Tokyo in 2026?** The Japanese raccoon dog with 399 observations, then the common raccoon with 182 and the red fox with 170 (iNaturalist, which counts 51 species of mammal there for 2026). The model named them by their scientific names: *Nyctereutes viverrinus*, *Procyon lotor* and *Vulpes vulpes*.
- **How many research papers are there about parvovirus vaccines for dogs, and which is the newest?** 2,734 papers for the search "canine parvovirus vaccine". The newest is "Canine parvovirus in Africa: Explaining persistent disease despite vaccination." in Vet Anim Sci, 5 September 2026. The count depends on the words the model searches for.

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
