package org.springframework.samples.petclinic.tokyo;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.samples.petclinic.upstream.InvalidArgumentException;

/**
 * One of the 62 municipalities of Tokyo: 23 special wards, 26 cities, 5 towns and 8
 * villages. The dataset names them in Japanese, and the schema also gives each one a name
 * in Latin letters with the Japanese suffix of its kind, because two of them share a
 * name: Toshima-ku is a ward, and Toshima-mura is a village on the Izu Islands.
 *
 * @param name the name in Latin letters, for example Setagaya-ku
 * @param japaneseName the name as the dataset writes it, for example 世田谷区
 * @param kind whether it is a ward, a city, a town or a village
 */
record TokyoMunicipality(String name, String japaneseName, Kind kind) {

	/**
	 * The kinds of municipality, each with the suffix of its Japanese name, the suffix of
	 * its name in Latin letters and the English words a client may write in its place.
	 */
	enum Kind {

		WARD("区", "ku", "ku", "ward"), CITY("市", "shi", "shi", "city"), TOWN("町", "machi", "machi", "town"),
		VILLAGE("村", "mura", "mura", "village");

		private final String japaneseSuffix;

		private final String suffix;

		private final List<String> words;

		Kind(String japaneseSuffix, String suffix, String... words) {
			this.japaneseSuffix = japaneseSuffix;
			this.suffix = suffix;
			this.words = List.of(words);
		}

	}

	// the order of the dataset: the wards, the cities, the towns and village of western
	// Tokyo, and the towns and villages of the islands
	private static final List<TokyoMunicipality> ALL = List.of(ward("Chiyoda", "千代田区"), ward("Chuo", "中央区"),
			ward("Minato", "港区"), ward("Shinjuku", "新宿区"), ward("Bunkyo", "文京区"), ward("Taito", "台東区"),
			ward("Sumida", "墨田区"), ward("Koto", "江東区"), ward("Shinagawa", "品川区"), ward("Meguro", "目黒区"),
			ward("Ota", "大田区"), ward("Setagaya", "世田谷区"), ward("Shibuya", "渋谷区"), ward("Nakano", "中野区"),
			ward("Suginami", "杉並区"), ward("Toshima", "豊島区"), ward("Kita", "北区"), ward("Arakawa", "荒川区"),
			ward("Itabashi", "板橋区"), ward("Nerima", "練馬区"), ward("Adachi", "足立区"), ward("Katsushika", "葛飾区"),
			ward("Edogawa", "江戸川区"), city("Hachioji", "八王子市"), city("Tachikawa", "立川市"), city("Musashino", "武蔵野市"),
			city("Mitaka", "三鷹市"), city("Ome", "青梅市"), city("Fuchu", "府中市"), city("Akishima", "昭島市"),
			city("Chofu", "調布市"), city("Machida", "町田市"), city("Koganei", "小金井市"), city("Kodaira", "小平市"),
			city("Hino", "日野市"), city("Higashimurayama", "東村山市"), city("Kokubunji", "国分寺市"), city("Kunitachi", "国立市"),
			city("Fussa", "福生市"), city("Komae", "狛江市"), city("Higashiyamato", "東大和市"), city("Kiyose", "清瀬市"),
			city("Higashikurume", "東久留米市"), city("Musashimurayama", "武蔵村山市"), city("Tama", "多摩市"), city("Inagi", "稲城市"),
			city("Hamura", "羽村市"), city("Akiruno", "あきる野市"), city("Nishitokyo", "西東京市"), town("Mizuho", "瑞穂町"),
			town("Hinode", "日の出町"), village("Hinohara", "檜原村"), town("Okutama", "奥多摩町"), town("Oshima", "大島町"),
			village("Toshima", "利島村"), village("Niijima", "新島村"), village("Kozushima", "神津島村"),
			village("Miyake", "三宅村"), village("Mikurajima", "御蔵島村"), town("Hachijo", "八丈町"),
			village("Aogashima", "青ケ島村"), village("Ogasawara", "小笠原村"));

	// a name, then a hyphen or a space, then the suffix or the English word of a kind
	private static final Pattern WITH_KIND = Pattern.compile("(.+?)[\\s-]+(ku|ward|shi|city|machi|town|mura|village)");

	/**
	 * The municipality that the dataset names this way. A name that is new to this class
	 * keeps its Japanese name in both fields, and takes its kind from its last character.
	 */
	static TokyoMunicipality ofJapaneseName(String japaneseName) {
		for (TokyoMunicipality municipality : ALL) {
			if (municipality.japaneseName.equals(japaneseName)) {
				return municipality;
			}
		}
		for (Kind kind : Kind.values()) {
			if (japaneseName.endsWith(kind.japaneseSuffix)) {
				return new TokyoMunicipality(japaneseName, japaneseName, kind);
			}
		}
		return new TokyoMunicipality(japaneseName, japaneseName, Kind.CITY);
	}

	/**
	 * The municipality with this Japanese name, or null when the name is of something
	 * else, such as 区部, the sum of the wards. The village 青ケ島村 is found under its other
	 * spelling 青ヶ島村 too.
	 */
	static TokyoMunicipality known(String japaneseName) {
		String name = (japaneseName != null) ? japaneseName.replace('ヶ', 'ケ') : null;
		for (TokyoMunicipality municipality : ALL) {
			if (municipality.japaneseName.equals(name)) {
				return municipality;
			}
		}
		return null;
	}

	/**
	 * Finds the municipality a client named. The Japanese name matches, and so does the
	 * name in Latin letters in upper or lower case, with or without the suffix of its
	 * kind: Setagaya-ku, Setagaya, Setagaya Ward and Setagaya City all name 世田谷区. The
	 * wards call themselves cities in English, so City matches a ward as well.
	 * @throws InvalidArgumentException when the name does not match a municipality, or
	 * matches two
	 */
	static TokyoMunicipality named(String text) {
		String wanted = text.strip();
		for (TokyoMunicipality municipality : ALL) {
			if (municipality.japaneseName.equals(wanted)) {
				return municipality;
			}
		}
		String latin = Normalizer.normalize(wanted, Normalizer.Form.NFD)
			.replaceAll("\\p{M}", "")
			.toLowerCase(Locale.ROOT);
		Matcher withKind = WITH_KIND.matcher(latin);
		String base = letters(withKind.matches() ? withKind.group(1) : latin);
		String kindWord = withKind.matches() ? withKind.group(2) : null;
		List<TokyoMunicipality> matches = ALL.stream()
			.filter((municipality) -> municipality.baseName().equals(base))
			.filter((municipality) -> kindWord == null || municipality.isOfKind(kindWord))
			.toList();
		if (matches.size() == 1) {
			return matches.get(0);
		}
		if (matches.isEmpty()) {
			throw new InvalidArgumentException(("Tokyo does not have a municipality named %s. Write a name as "
					+ "Setagaya-ku, Hachioji-shi, Okutama-machi or Hinohara-mura, or in Japanese, such as 世田谷区.")
				.formatted(wanted));
		}
		throw new InvalidArgumentException("%s names %d municipalities of Tokyo: %s. Use one of these names."
			.formatted(wanted, matches.size(), String.join(" and ", matches.stream().map((m) -> m.name).toList())));
	}

	private boolean isOfKind(String word) {
		// in English a special ward calls itself a city, as in Shibuya City
		return this.kind.words.contains(word) || (word.equals("city") && (this.kind == Kind.WARD));
	}

	private String baseName() {
		return letters(this.name.substring(0, this.name.lastIndexOf('-')).toLowerCase(Locale.ROOT));
	}

	private static String letters(String text) {
		return text.replaceAll("[\\s-]", "");
	}

	private static TokyoMunicipality ward(String base, String japaneseName) {
		return of(base, japaneseName, Kind.WARD);
	}

	private static TokyoMunicipality city(String base, String japaneseName) {
		return of(base, japaneseName, Kind.CITY);
	}

	private static TokyoMunicipality town(String base, String japaneseName) {
		return of(base, japaneseName, Kind.TOWN);
	}

	private static TokyoMunicipality village(String base, String japaneseName) {
		return of(base, japaneseName, Kind.VILLAGE);
	}

	private static TokyoMunicipality of(String base, String japaneseName, Kind kind) {
		return new TokyoMunicipality(base + "-" + kind.suffix, japaneseName, kind);
	}

}
