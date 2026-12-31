package com.penutflow.app.data

data class LanguageInfo(
    val code: String,
    val badge: String,
    val name: String,
    val nativeName: String
)

data class ModelPack(
    val id: String,
    val fileName: String,
    val title: String,
    val sizeMb: Double,
    val languages: List<LanguageInfo>
) {
    val primaryUrl: String
        get() = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/$fileName.gz"

    val fallbackUrl: String
        get() = "https://raw.githubusercontent.com/dkaraush/tinyasr/main/models/$fileName.gz"
}

object LanguageCatalog {
    const val VAD_FILE = "silero_vad.onnx"
    const val PARA_FILE = "tinypar.tpar"
    const val VAD_SIZE_MB = 1.9
    const val PARA_SIZE_MB = 0.7

    const val HF_BASE = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models"
    const val GH_BASE = "https://raw.githubusercontent.com/dkaraush/tinyasr/main/models"

    val packs: List<ModelPack> = listOf(
        ModelPack(
            id = "en-ru-uk",
            fileName = "en-ru-uk.tzf",
            title = "English, Russian, Ukrainian",
            sizeMb = 33.4,
            languages = listOf(
                LanguageInfo("en", "EN", "English", "English"),
                LanguageInfo("ru", "RU", "Russian", "Русский"),
                LanguageInfo("uk", "UK", "Ukrainian", "Українська")
            )
        ),
        ModelPack(
            id = "hi-mr-ur",
            fileName = "hi-mr-ur.tzf",
            title = "Hindi, Marathi, Urdu",
            sizeMb = 31.8,
            languages = listOf(
                LanguageInfo("hi", "HI", "Hindi", "हिन्दी"),
                LanguageInfo("hi-Deva", "HI", "Hindi (Devanagari)", "हिन्दी (देवनागरी)"),
                LanguageInfo("mr", "MR", "Marathi", "मराठी"),
                LanguageInfo("mr-Deva", "MR", "Marathi (Devanagari)", "मराठी (देवनागरी)"),
                LanguageInfo("ur", "UR", "Urdu", "اردو")
            )
        ),
        ModelPack(
            id = "en-es-it-pt",
            fileName = "en-es-it-pt.tzf",
            title = "Spanish, Italian, Portuguese",
            sizeMb = 32.2,
            languages = listOf(
                LanguageInfo("es", "ES", "Spanish", "Español"),
                LanguageInfo("it", "IT", "Italian", "Italiano"),
                LanguageInfo("pt", "PT", "Portuguese", "Português")
            )
        ),
        ModelPack(
            id = "fr-de",
            fileName = "fr-de.tzf",
            title = "French, German",
            sizeMb = 32.3,
            languages = listOf(
                LanguageInfo("fr", "FR", "French", "Français"),
                LanguageInfo("de", "DE", "German", "Deutsch")
            )
        ),
        ModelPack(
            id = "zh",
            fileName = "zh.tzf",
            title = "Chinese",
            sizeMb = 37.2,
            languages = listOf(
                LanguageInfo("zh-Hans", "ZH", "Chinese (Simplified)", "简体中文"),
                LanguageInfo("zh-Hant", "ZH", "Chinese (Traditional)", "繁體中文")
            )
        ),
        ModelPack(
            id = "ja",
            fileName = "ja.tzf",
            title = "Japanese",
            sizeMb = 37.0,
            languages = listOf(
                LanguageInfo("ja", "JA", "Japanese", "日本語"),
                LanguageInfo("ja-Hira", "JA", "Japanese (Hiragana)", "ひらがな"),
                LanguageInfo("ja-Kana", "JA", "Japanese (Katakana)", "カタカナ")
            )
        ),
        ModelPack(
            id = "ko",
            fileName = "ko.tzf",
            title = "Korean",
            sizeMb = 36.0,
            languages = listOf(
                LanguageInfo("ko", "KO", "Korean", "한국어")
            )
        ),
        ModelPack(
            id = "ar",
            fileName = "ar.tzf",
            title = "Arabic (Standard + Dialects)",
            sizeMb = 31.3,
            languages = listOf(
                LanguageInfo("ar", "AR", "Arabic (Standard)", "العربية"),
                LanguageInfo("ar-EG", "EG", "Arabic (Egyptian)", "مصري"),
                LanguageInfo("ar-Levantine", "LV", "Arabic (Levantine)", "شامي"),
                LanguageInfo("ar-Gulf", "GL", "Arabic (Gulf)", "خليجي"),
                LanguageInfo("ar-IQ", "IQ", "Arabic (Iraqi)", "عراقي"),
                LanguageInfo("ar-MA", "MA", "Arabic (Moroccan)", "دارجة"),
                LanguageInfo("ar-DZ", "DZ", "Arabic (Algerian)", "جزائري"),
                LanguageInfo("ar-TN", "TN", "Arabic (Tunisian)", "تونسي"),
                LanguageInfo("ar-LY", "LY", "Arabic (Libyan)", "ليبي"),
                LanguageInfo("ar-SD", "SD", "Arabic (Sudanese)", "سوداني"),
                LanguageInfo("ar-YE", "YE", "Arabic (Yemeni)", "يمني"),
                LanguageInfo("ar-MR", "MR", "Arabic (Mauritanian)", "حساني")
            )
        ),
        ModelPack(
            id = "ta-te-kn-ml",
            fileName = "ta-te-kn-ml.tzf",
            title = "Tamil, Telugu, Kannada, Malayalam",
            sizeMb = 37.0,
            languages = listOf(
                LanguageInfo("ta", "TA", "Tamil", "தமிழ்"),
                LanguageInfo("te", "TE", "Telugu", "తెలుగు"),
                LanguageInfo("kn", "KN", "Kannada", "ಕನ್ನಡ"),
                LanguageInfo("ml", "ML", "Malayalam", "മലയാളം")
            )
        ),
        ModelPack(
            id = "gu-bn-pa-si-or-as",
            fileName = "gu-bn-pa-si-or-as.tzf",
            title = "Gujarati, Punjabi, Sinhala, Odia, Assamese, Bengali",
            sizeMb = 36.5,
            languages = listOf(
                LanguageInfo("gu", "GU", "Gujarati", "ગુજરાતી"),
                LanguageInfo("pa", "PA", "Punjabi", "ਪੰਜਾਬੀ"),
                LanguageInfo("si", "SI", "Sinhala", "සිංහල"),
                LanguageInfo("or", "OR", "Odia", "ଓଡ଼ିଆ"),
                LanguageInfo("as", "AS", "Assamese", "অসমীয়া"),
                LanguageInfo("bn", "BN", "Bengali (Pack)", "বাংলা")
            )
        ),
        ModelPack(
            id = "bn",
            fileName = "bn.tzf",
            title = "Bengali (Dedicated)",
            sizeMb = 34.2,
            languages = listOf(
                LanguageInfo("bn", "BN", "Bengali", "বাংলা")
            )
        ),
        ModelPack(
            id = "id-ms",
            fileName = "id-ms.tzf",
            title = "Indonesian, Malay",
            sizeMb = 31.3,
            languages = listOf(
                LanguageInfo("id", "ID", "Indonesian", "Bahasa Indonesia"),
                LanguageInfo("ms", "MS", "Malay", "Bahasa Melayu")
            )
        ),
        ModelPack(
            id = "tr-az",
            fileName = "tr-az.tzf",
            title = "Turkish, Azerbaijani",
            sizeMb = 31.3,
            languages = listOf(
                LanguageInfo("tr", "TR", "Turkish", "Türkçe"),
                LanguageInfo("az", "AZ", "Azerbaijani", "Azərbaycan")
            )
        ),
        ModelPack(
            id = "vi",
            fileName = "vi.tzf",
            title = "Vietnamese",
            sizeMb = 35.1,
            languages = listOf(
                LanguageInfo("vi", "VI", "Vietnamese", "Tiếng Việt")
            )
        ),
        ModelPack(
            id = "th-lo",
            fileName = "th-lo.tzf",
            title = "Thai, Lao",
            sizeMb = 35.1,
            languages = listOf(
                LanguageInfo("th", "TH", "Thai", "ไทย"),
                LanguageInfo("lo", "LO", "Lao", "ລາວ")
            )
        ),
        ModelPack(
            id = "nl-sv-no-da-is-af",
            fileName = "nl-sv-no-da-is-af.tzf",
            title = "Dutch, Swedish, Norwegian, Danish, Icelandic, Afrikaans",
            sizeMb = 36.5,
            languages = listOf(
                LanguageInfo("nl", "NL", "Dutch", "Nederlands"),
                LanguageInfo("sv", "SV", "Swedish", "Svenska"),
                LanguageInfo("no-Bokmål", "NB", "Norwegian (Bokmål)", "Norsk Bokmål"),
                LanguageInfo("no-Nynorsk", "NN", "Norwegian (Nynorsk)", "Norsk Nynorsk"),
                LanguageInfo("da", "DA", "Danish", "Dansk"),
                LanguageInfo("is", "IS", "Icelandic", "Íslenska"),
                LanguageInfo("af", "AF", "Afrikaans", "Afrikaans")
            )
        ),
        ModelPack(
            id = "pl-cs-sk",
            fileName = "pl-cs-sk.tzf",
            title = "Polish, Czech, Slovak",
            sizeMb = 31.8,
            languages = listOf(
                LanguageInfo("pl", "PL", "Polish", "Polski"),
                LanguageInfo("cs", "CS", "Czech", "Čeština"),
                LanguageInfo("sk", "SK", "Slovak", "Slovenčina")
            )
        ),
        ModelPack(
            id = "fa",
            fileName = "fa.tzf",
            title = "Persian",
            sizeMb = 35.8,
            languages = listOf(
                LanguageInfo("fa", "FA", "Persian", "فارسی")
            )
        ),
        ModelPack(
            id = "yue",
            fileName = "yue.tzf",
            title = "Cantonese",
            sizeMb = 37.9,
            languages = listOf(
                LanguageInfo("yue", "YUE", "Cantonese", "廣東話")
            )
        ),
        ModelPack(
            id = "he",
            fileName = "he.tzf",
            title = "Hebrew",
            sizeMb = 36.1,
            languages = listOf(
                LanguageInfo("he", "HE", "Hebrew", "עברית")
            )
        ),
        ModelPack(
            id = "bg-sr-hr-bs-sl-mk",
            fileName = "bg-sr-hr-bs-sl-mk.tzf",
            title = "Bulgarian, Serbian, Croatian, Bosnian, Slovenian, Macedonian",
            sizeMb = 35.8,
            languages = listOf(
                LanguageInfo("bg", "BG", "Bulgarian", "Български"),
                LanguageInfo("sr", "SR", "Serbian (Cyrillic)", "Српски"),
                LanguageInfo("sr_latn", "SR", "Serbian (Latin)", "Srpski"),
                LanguageInfo("hr", "HR", "Croatian", "Hrvatski"),
                LanguageInfo("bs", "BS", "Bosnian", "Bosanski"),
                LanguageInfo("sl", "SL", "Slovenian", "Slovenščina"),
                LanguageInfo("mk", "MK", "Macedonian", "Македонски")
            )
        ),
        ModelPack(
            id = "hu-fi-et",
            fileName = "hu-fi-et.tzf",
            title = "Hungarian, Finnish, Estonian",
            sizeMb = 36.2,
            languages = listOf(
                LanguageInfo("hu", "HU", "Hungarian", "Magyar"),
                LanguageInfo("fi", "FI", "Finnish", "Suomi"),
                LanguageInfo("et", "ET", "Estonian", "Eesti")
            )
        ),
        ModelPack(
            id = "ro-sq",
            fileName = "ro-sq.tzf",
            title = "Romanian, Albanian",
            sizeMb = 35.1,
            languages = listOf(
                LanguageInfo("ro", "RO", "Romanian", "Română"),
                LanguageInfo("sq", "SQ", "Albanian", "Shqip")
            )
        ),
        ModelPack(
            id = "el",
            fileName = "el.tzf",
            title = "Greek",
            sizeMb = 34.2,
            languages = listOf(
                LanguageInfo("el", "EL", "Greek", "Ελληνικά")
            )
        ),
        ModelPack(
            id = "uz",
            fileName = "uz.tzf",
            title = "Uzbek",
            sizeMb = 34.2,
            languages = listOf(
                LanguageInfo("uz-Latn", "UZ", "Uzbek (Latin)", "Oʻzbekcha"),
                LanguageInfo("uz-Latin-Russian", "UZ", "Uzbek (Mixed)", "Oʻzbek (Mixed)"),
                LanguageInfo("uz-Cyrl", "UZ", "Uzbek (Cyrillic)", "Ўзбекча")
            )
        ),
        ModelPack(
            id = "kk-ky",
            fileName = "kk-ky.tzf",
            title = "Kazakh, Kyrgyz",
            sizeMb = 36.0,
            languages = listOf(
                LanguageInfo("kk", "KK", "Kazakh", "Қазақша"),
                LanguageInfo("ky", "KY", "Kyrgyz", "Кыргызча")
            )
        ),
        ModelPack(
            id = "ka-hy",
            fileName = "ka-hy.tzf",
            title = "Georgian, Armenian",
            sizeMb = 35.1,
            languages = listOf(
                LanguageInfo("ka", "KA", "Georgian", "ქართული"),
                LanguageInfo("hy", "HY", "Armenian", "Հայերեն")
            )
        ),
        ModelPack(
            id = "lt-lv",
            fileName = "lt-lv.tzf",
            title = "Lithuanian, Latvian",
            sizeMb = 35.1,
            languages = listOf(
                LanguageInfo("lt", "LT", "Lithuanian", "Lietuvių"),
                LanguageInfo("lv", "LV", "Latvian", "Latviešu")
            )
        ),
        ModelPack(
            id = "ku",
            fileName = "ku.tzf",
            title = "Kurdish",
            sizeMb = 35.1,
            languages = listOf(
                LanguageInfo("ku-Kurmanji", "KU", "Kurdish (Kurmanji)", "Kurmancî"),
                LanguageInfo("ku-Sorani", "KU", "Kurdish (Sorani)", "کوردیی ناوەندی")
            )
        ),
        ModelPack(
            id = "my",
            fileName = "my.tzf",
            title = "Burmese",
            sizeMb = 34.2,
            languages = listOf(
                LanguageInfo("my", "MY", "Burmese", "မြန်မာ")
            )
        ),
        ModelPack(
            id = "en-km",
            fileName = "en-km.tzf",
            title = "Khmer",
            sizeMb = 30.1,
            languages = listOf(
                LanguageInfo("km", "KM", "Khmer", "ខ្មែរ")
            )
        ),
        ModelPack(
            id = "am",
            fileName = "am.tzf",
            title = "Amharic",
            sizeMb = 35.0,
            languages = listOf(
                LanguageInfo("am", "AM", "Amharic", "አማርኛ")
            )
        ),
        ModelPack(
            id = "be",
            fileName = "be.tzf",
            title = "Belarusian",
            sizeMb = 35.1,
            languages = listOf(
                LanguageInfo("be", "BE", "Belarusian", "Беларуская")
            )
        ),
        ModelPack(
            id = "tt-ba",
            fileName = "tt-ba.tzf",
            title = "Tatar, Bashkir",
            sizeMb = 36.0,
            languages = listOf(
                LanguageInfo("tt", "TT", "Tatar", "Татарча"),
                LanguageInfo("ba", "BA", "Bashkir", "Башҡортса")
            )
        ),
        ModelPack(
            id = "mn",
            fileName = "mn.tzf",
            title = "Mongolian",
            sizeMb = 35.0,
            languages = listOf(
                LanguageInfo("mn", "MN", "Mongolian", "Монгол")
            )
        ),
        ModelPack(
            id = "tg",
            fileName = "tg.tzf",
            title = "Tajik",
            sizeMb = 35.0,
            languages = listOf(
                LanguageInfo("tg", "TG", "Tajik", "Тоҷикӣ")
            )
        ),
        ModelPack(
            id = "tk",
            fileName = "tk.tzf",
            title = "Turkmen",
            sizeMb = 35.0,
            languages = listOf(
                LanguageInfo("tk", "TK", "Turkmen", "Türkmençe")
            )
        )
    )

    fun findPack(packId: String): ModelPack? = packs.firstOrNull { it.id == packId }

    fun findLanguage(packId: String, langCode: String): LanguageInfo? =
        findPack(packId)?.languages?.firstOrNull { it.code.equals(langCode, ignoreCase = true) }
}
