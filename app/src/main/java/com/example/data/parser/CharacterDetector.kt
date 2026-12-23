package com.example.data.parser

/**
 * Maps internal CyberConnect2 Storm Connections / Storm 4 character codes
 * to readable character names. Always preserves unknown internal identifiers.
 */
object CharacterDetector {

    private val KNOWN_CHARACTERS: Map<String, String> = mapOf(
        "1nrt" to "Naruto Uzumaki (Part I)",
        "2nrt" to "Naruto Uzumaki",
        "3nrt" to "Naruto Uzumaki (Sage Mode)",
        "4nrt" to "Naruto Uzumaki (Kurama Link)",
        "5nrt" to "Naruto Uzumaki (Six Paths)",
        "6nrt" to "Naruto Uzumaki (Baryon Mode)",
        "7nrt" to "Naruto Uzumaki (The Last)",
        "8nrt" to "Naruto Uzumaki (Hokage)",
        "1ssk" to "Sasuke Uchiha (Part I)",
        "2ssk" to "Sasuke Uchiha",
        "3ssk" to "Sasuke Uchiha (Taka)",
        "4ssk" to "Sasuke Uchiha (Rinne Sharingan)",
        "5ssk" to "Sasuke Uchiha (The Last)",
        "6ssk" to "Sasuke Uchiha (Supporting Kage)",
        "7ssk" to "Sasuke Uchiha (Wandering Shinobi)",
        "2brt" to "Boruto Uzumaki",
        "3brt" to "Boruto Uzumaki (Karma)",
        "4brt" to "Boruto Uzumaki (Borushiki)",
        "2kwa" to "Kawaki",
        "3kwa" to "Kawaki (Karma Progression)",
        "2srd" to "Sarada Uchiha",
        "2mts" to "Mitsuki",
        "2skr" to "Sakura Haruno",
        "2kks" to "Kakashi Hatake",
        "3kks" to "Kakashi Hatake (Dual Sharingan)",
        "2itc" to "Itachi Uchiha",
        "3itc" to "Itachi Uchiha (Reanimation)",
        "2mdr" to "Madara Uchiha",
        "3mdr" to "Madara Uchiha (Six Paths)",
        "2obt" to "Obito Uchiha",
        "3obt" to "Obito Uchiha (Ten Tails)",
        "2tbt" to "Tobi",
        "2min" to "Minato Namikaze",
        "3min" to "Minato Namikaze (Reanimation)",
        "2hsh" to "Hashirama Senju",
        "2tbr" to "Tobirama Senju",
        "2hzn" to "Hiruzen Sarutobi",
        "2pni" to "Pain",
        "2ngr" to "Nagato",
        "2kgn" to "Konan",
        "2jry" to "Jiraiya",
        "2orc" to "Orochimaru",
        "2tsn" to "Tsunade",
        "2gar" to "Gaara",
        "2hin" to "Hinata Hyuga",
        "2njy" to "Neji Hyuga",
        "2roc" to "Rock Lee",
        "2gai" to "Might Guy",
        "2skm" to "Shikamaru Nara",
        "2chj" to "Choji Akimichi",
        "2ino" to "Ino Yamanaka",
        "2kba" to "Kiba Inuzuka",
        "2shn" to "Shino Aburame",
        "2tnt" to "Tenten",
        "2ksm" to "Kisame Hoshigaki",
        "2ddr" to "Deidara",
        "2ssr" to "Sasori",
        "2hdn" to "Hidan",
        "2kkz" to "Kakuzu",
        "2kgu" to "Kaguya Otsutsuki",
        "2mmy" to "Momoshiki Otsutsuki",
        "2ksh" to "Kinshiki Otsutsuki",
        "2jgn" to "Jigen",
        "2isw" to "Isshiki Otsutsuki",
        "2dlt" to "Delta",
        "2kjk" to "Koji Kashin",
        "2brm" to "Boro",
        "2ind" to "Indra Otsutsuki",
        "2ash" to "Ashura Otsutsuki",
        "2krs" to "Kurenai Yuhi",
        "2ssm" to "Shisui Uchiha",
        "2knk" to "Kankuro",
        "2tmr" to "Temari",
        "2kil" to "Killer Bee",
        "2rkg" to "Ay (Fourth Raikage)",
        "2mzk" to "Mei Terumi",
        "2onok" to "Onoki",
        "2dnz" to "Danzo Shimura",
        "2kbt" to "Kabuto Yakushi",
        "2sgt" to "Suigetsu Hozuki",
        "2jug" to "Jugo",
        "2krn" to "Karin",
        "2hkr" to "Hagomoro Otsutsuki",
        "2mri" to "Merz",
        "2nns" to "Nanashi Uchiha",
    )

    // Matches internal IDs such as 2nrt, 4ssk, 3brt in paths, node names, or identifiers
    private val CHAR_ID_REGEX = Regex("""(?:^|[/_.\-\s])([1-9][a-z]{3,4})(?:$|[/_.\-\s]|(?:prm|mot|skl|act|bod|cmb|awk|nnt|oug))""", RegexOption.IGNORE_CASE)

    fun extractCharacterId(text: String): String? {
        val lower = text.lowercase()
        // Prioritize exact known key matches first
        for (key in KNOWN_CHARACTERS.keys) {
            val pattern = Regex("""(?:^|[/_.\-\s])$key(?:$|[/_.\-\s]|prm|mot|skl|act|cmb|awk|nnt|oug|bod)""")
            if (pattern.containsMatchIn(lower)) {
                return key
            }
        }
        val match = CHAR_ID_REGEX.find(lower)
        return match?.groupValues?.getOrNull(1)?.lowercase()
    }

    fun resolveDisplayName(internalId: String): Pair<String, Boolean> {
        val key = internalId.lowercase()
        val known = KNOWN_CHARACTERS[key]
        return if (known != null) {
            known to true
        } else {
            internalId to false
        }
    }
}
