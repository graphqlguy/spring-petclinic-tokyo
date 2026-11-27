# The public service behind the schema

The `mock` profile answers with the responses in this folder, recorded from the open data API of the Tokyo Metropolitan Government at https://service.api.metro.tokyo.lg.jp. The dog registrations by municipality were recorded on 23 November 2026, and the other tables on 27 November 2026. The recordings are reproduced as the service sent them. They hold the telephone numbers of animal hospitals and of public offices, which the publishers list in these tables.

Each table is credited to the office that publishes it. The page of each table at `https://spec.api.metro.tokyo.lg.jp/spec/{apiId}` names its licence, and for the tables below it is CC BY (クリエイティブ・コモンズ 表示). For the yearbook the licence was read from the page of one table of each of its 23 datasets, one for each chapter and two for chapter 19. The catalogue record of the dog registrations gives the version as 4.0. The enum `TokyoTable` and `application.properties` hold the ids.

| Tables | Publisher | Recordings |
|---|---|---|
| Dog registrations and rabies vaccinations by municipality; animals the Animal Care and Consultation Center took in; animal welfare promoters; offices to call about a lost dog or cat | Tokyo Metropolitan Government, Bureau of Public Health | `dog-registrations.json`, `animal-centre-intake.json`, `animal-welfare-promoters.json`, `lost-pet-contacts.json` |
| Animal hospitals that work with the city, two lists | Machida City | `machida-hospitals-registration.json`, `machida-hospitals-subsidy.json` |
| Registered dogs; dog bites | Fuchu City | `fuchu-dog-registrations.json`, `fuchu-dog-bites.json` |
| Registered dogs; dead animals collected | Taito City | `taito-dog-registrations.json`, `taito-animal-carcasses.json` |
| Rabies vaccinations | Komae City | `komae-rabies-vaccinations.json` |
| Tokyo Statistical Yearbook of Reiwa 6, table 17-18: animals and visitors of the zoos | Tokyo Metropolitan Government, Bureau of General Affairs | `ueno-zoo-animals.json`, `ueno-zoo-visitors.json`, `tama-zoo-animals.json`, `tama-zoo-visitors.json`, `inokashira-visitors.json`, `kasai-visitors.json` |
| Tokyo Statistical Yearbook of Reiwa 6, 274 of its tables. `src/main/resources/tokyo-yearbook/tables.json` lists them with their numbers, titles and ids | Tokyo Metropolitan Government, Bureau of General Affairs | The 274 files in the folder `tokyo-yearbook` |

The licence of the dog registrations was read on 23 November 2026 from the catalogue record of the dataset, and the licences of the other tables on 27 November 2026 from their pages. A publisher can change its terms, so read its own page before you reuse the data.
