package org.springframework.samples.petclinic.tokyo;

/**
 * The tables of the Tokyo open data catalogue that the schema reads, besides the dog
 * registrations by municipality. Each table is an API of its own, and its id is the last
 * part of the path <code>/api/{apiId}/json</code>. The id starts with the id of the
 * dataset in the catalogue, and
 * <code>https://spec.api.metro.tokyo.lg.jp/spec/{apiId}</code> documents the table.
 */
enum TokyoTable {

	/**
	 * 東京都動物愛護相談センター 統計資料, 動物取扱頭数の推移: the animals the Animal Care and Consultation Center
	 * took in, by fiscal year. Bureau of Public Health.
	 */
	ANIMAL_CENTRE_INTAKE("t000055d0000000427-d6f06bfad25c3a28dfe0dd34e592f46e-0"),

	/**
	 * 動物愛護推進員: the animal welfare promoters of each municipality. Bureau of Public
	 * Health.
	 */
	ANIMAL_WELFARE_PROMOTERS("t000055d0000000428-983e0ec02bf4c70dc046875976df20f1-0"),

	/**
	 * 犬、猫を逃がしてしまった飼い主の方へ, お問い合わせ先: whom to call about a lost dog or cat. Bureau of Public
	 * Health.
	 */
	LOST_PET_CONTACTS("t000055d0000000590-732ce854d8b39d781e77b164611ac981-0"),

	/**
	 * 動物病院一覧, 犬登録・狂犬病予防注射済票交付の委託動物病院: the animal hospitals that hand out dog licences and
	 * vaccination tags for Machida City.
	 */
	MACHIDA_HOSPITALS_FOR_REGISTRATION("t132098d0000000113-5da454ef79609cc0e9a0c87853ad1d35-0"),

	/**
	 * 動物病院一覧, 動物愛護関連補助金指定動物病院: the animal hospitals Machida City designates for its
	 * animal welfare subsidies.
	 */
	MACHIDA_HOSPITALS_FOR_SUBSIDIES("t132098d0000000113-b7b64d6fbb74f148bb2ddae70c3dfb24-0"),

	/**
	 * 府中市統計書, 飼い犬の登録数、狂犬病予防注射状況及び死亡届出数: the registered dogs of Fuchu City.
	 */
	FUCHU_DOG_REGISTRATIONS("t132063d0000000006-49510e55c08921268e8f9e29d0f2de56-0"),

	/**
	 * 府中市統計書, 咬傷件数: the dog bites reported in Fuchu City.
	 */
	FUCHU_DOG_BITES("t132063d0000000006-e2be9956c2fa2721ab9b3f1cc72d2611-0"),

	/**
	 * 台東区行政資料集, 犬の登録及び狂犬病予防注射済票交付数: the registered dogs of Taito City.
	 */
	TAITO_DOG_REGISTRATIONS("t131067d0000000317-dceac4247d7ed9f22d4a4c5640b93994-0"),

	/**
	 * 台東区行政資料集, 動物死体処理件数: the dead animals Taito City collected.
	 */
	TAITO_ANIMAL_CARCASSES("t131067d0000000336-e024c34374bd070e10fab5c0c949607a-0"),

	/**
	 * 狂犬病予防の状況: the rabies vaccinations of Komae City.
	 */
	KOMAE_RABIES_VACCINATIONS("t132195d0000000379-24488d726cf73ff1b7d564477db86aa4-0"),

	/**
	 * 東京都統計年鑑 令和6年, 17-18 (1) a: the animals of Ueno Zoological Gardens by class. Bureau
	 * of General Affairs, as are the tables below.
	 */
	UENO_ZOO_ANIMALS("t000003d2000001163-58fdf6ed96f064a4703c894c198dda13-0"),

	/**
	 * 17-18 (1) b: the visitors of Ueno Zoological Gardens by month.
	 */
	UENO_ZOO_VISITORS("t000003d2000001163-26d024e8b150618ae9221902c7f4e860-0"),

	/**
	 * 17-18 (2) a: the animals of Tama Zoological Park by class.
	 */
	TAMA_ZOO_ANIMALS("t000003d2000001163-bfc00c589a3dd7fdea39ae9ea04326d8-0"),

	/**
	 * 17-18 (2) b: the visitors of Tama Zoological Park.
	 */
	TAMA_ZOO_VISITORS("t000003d2000001163-4779b2babea31aaf6e570db30548ebfc-0"),

	/**
	 * 17-18 (3): the visitors of Inokashira Park Zoo.
	 */
	INOKASHIRA_ZOO_VISITORS("t000003d2000001163-defab39603f38bbab3f0963f35adbb80-0"),

	/**
	 * 17-18 (4): the visitors of Tokyo Sea Life Park.
	 */
	KASAI_AQUARIUM_VISITORS("t000003d2000001163-408e843f37e237638edfb3329e2a9072-0");

	private final String apiId;

	TokyoTable(String apiId) {
		this.apiId = apiId;
	}

	String apiId() {
		return this.apiId;
	}

}
