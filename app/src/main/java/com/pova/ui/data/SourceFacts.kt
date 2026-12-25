package com.pova.ui.data

/** Picture quality, best first. [label] is what the source list calls the group. */
enum class SourceQuality(val label: String, internal val pattern: Regex?) {
    UHD("4K", Regex("""(?i)\b(2160p|4k|uhd)\b""")),
    FULL_HD("1080p", Regex("""(?i)\b(1080p|fhd)\b""")),
    HD("720p", Regex("""(?i)\b720p\b""")),
    SD("SD", Regex("""(?i)\b(480p|360p|sd)\b""")),
    UNKNOWN("Other", null),
}

/** What a detail is about. Each kind has its own colour. */
enum class FactKind { SERVICE, RIP, PICTURE, SOUND, LANGUAGE }

data class SourceDetail(val kind: FactKind, val name: String)

/** What a source says about itself, read from the free text add-ons send. */
data class SourceFacts(
    val quality: SourceQuality,
    /** Ready to stream from a debrid cache. */
    val cached: Boolean,
    val seeds: Int,
    val sizeMb: Double,
    /** Service, rip, HDR, sound, codec and languages, in reading order. */
    val badges: List<SourceDetail>,
) {
    val details: List<String> get() = badges.map { it.name }
    val size: String?
        get() = when {
            sizeMb <= 0 -> null
            sizeMb >= 1024 -> "%.1f GB".format(java.util.Locale.ROOT, sizeMb / 1024)
            else -> "%.0f MB".format(java.util.Locale.ROOT, sizeMb)
        }
}

fun sourceFacts(source: StreamSource): SourceFacts {
    val text = "${source.name} ${source.title} ${source.addonName}"
    fun first(rules: List<Pair<Regex, String>>) = rules.firstOrNull { it.first.containsMatchIn(text) }?.second
    val size = SIZE.find(text)
    return SourceFacts(
        quality = SourceQuality.entries.firstOrNull { it.pattern?.containsMatchIn(text) == true } ?: SourceQuality.UNKNOWN,
        cached = CACHED.containsMatchIn(text),
        seeds = SEEDS.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0,
        sizeMb = size?.let { it.groupValues[1].toDouble() * if (it.groupValues[2].equals("GB", true)) 1024 else 1 } ?: 0.0,
        badges = buildList {
            fun add(kind: FactKind, name: String?) { if (name != null) add(SourceDetail(kind, name)) }
            add(FactKind.SERVICE, first(SERVICES))
            add(FactKind.RIP, first(RIPS))
            add(FactKind.PICTURE, "Dolby Vision".takeIf { DOLBY_VISION.containsMatchIn(text) })
            add(FactKind.PICTURE, first(HDR))
            add(FactKind.SOUND, first(SOUND))
            add(FactKind.PICTURE, first(CODECS))
            LANGUAGES.filter { it.first.containsMatchIn(text) }.take(2).forEach { add(FactKind.LANGUAGE, it.second) }
        },
    )
}

private val SIZE = Regex("""(?i)\b(\d+(?:\.\d+)?)\s*(GB|MB)\b""")
private val SEEDS = Regex("""(?i)(?:👤|seeders?|seeds?)\s*[:.]?\s*(\d+)""")
private val CACHED = Regex("""(?i)(⚡|\[(?:rd|tb|ad|pm)\+]|\bcached\b|\binstant\b)""")
private val DOLBY_VISION = Regex("""(?i)(dolby\s*vision|\bdv\b|\bdovi\b)""")

private fun rules(vararg rules: Pair<String, String>) = rules.map { Regex("(?i)" + it.first) to it.second }

// Within each list the first match wins, so the more specific name comes first.
// Words that are also film names ("Mad Max") only count right before the kind of file.
private val SERVICES = rules(
    """\b(netflix|nf)\b""" to "Netflix",
    """\b(prime\s*video|amzn|amazon)\b""" to "Prime Video",
    """\b(disney\+|dsnp|disneyplus)""" to "Disney+",
    """\b(jiohotstar|hotstar|jhs|hstr)\b""" to "Hotstar",
    """\b(apple\s*tv\+?|atvp|aptv)""" to "Apple TV+",
    """\b(hbo\s*max|hmax|max(?=[ ._-]+web))\b""" to "Max",
    """\b(zee5|zee)\b""" to "ZEE5",
    """\b(sonyliv|sliv)\b""" to "SonyLIV",
    """\b(jiocinema|jio\s*cinema|jic)\b""" to "JioCinema",
    """\bhulu\b""" to "Hulu",
    """\b(paramount|pmtp)\b""" to "Paramount+",
    """\b(peacock|pcok)\b""" to "Peacock",
    """\b(crunchyroll|cr(?=[ ._-]+web))\b""" to "Crunchyroll",
    """\b(sun\s*nxt)\b""" to "Sun NXT",
    """\baha(?=[ ._-]+web)\b""" to "Aha",
)
private val RIPS = rules(
    """\bremux\b""" to "Remux",
    """\b(blu[- ]?ray|bdrip|brrip)\b""" to "Blu-ray",
    """\bweb[- ]?dl\b""" to "WEB-DL",
    """\bweb[- ]?rip\b""" to "WEBRip",
    """\bhdtv\b""" to "HDTV",
)
private val HDR = rules("""\bhdr10\+""" to "HDR10+", """\bhdr10\b""" to "HDR10", """\bhdr\b""" to "HDR")
private val SOUND = rules(
    """(truehd.*atmos|atmos.*truehd)""" to "TrueHD Atmos",
    """\batmos\b""" to "Atmos",
    """\btruehd\b""" to "TrueHD",
    """\bdts[- ]?hd\b""" to "DTS-HD",
    """\bdts\b""" to "DTS",
    """\b(ddp|eac3|e-ac-3)[ .]?5[ .]?1""" to "DD+ 5.1",
    """\b(dd|ac3)[ .]?5[ .]?1""" to "DD 5.1",
    """\baac[ .]?5[ .]?1""" to "AAC 5.1",
    """\baac\b""" to "AAC",
)
private val CODECS = rules("""\bav1\b""" to "AV1", """\b(hevc|[xh][ .]?265)\b""" to "HEVC", """\b([xh][ .]?264|avc)\b""" to "H.264")
private val LANGUAGES = rules(
    """\bmulti\b""" to "Multi-audio", """\bdual\b""" to "Dual audio", """\b(hindi|hin)\b""" to "Hindi",
    """\b(telugu|tel)\b""" to "Telugu", """\b(tamil|tam)\b""" to "Tamil", """\b(malayalam|mal)\b""" to "Malayalam",
    """\b(kannada|kan)\b""" to "Kannada", """\b(english|eng)\b""" to "English", """\b(korean|kor)\b""" to "Korean",
    """\b(japanese|jpn)\b""" to "Japanese",
)
