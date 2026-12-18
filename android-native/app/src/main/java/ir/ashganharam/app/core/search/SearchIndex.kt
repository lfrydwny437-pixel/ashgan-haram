package ir.ashganharam.app.core.search

import java.io.InputStream

/**
 * Offline destination search over places, streets and points of interest of all of Iraq (OSM names in Arabic,
 * Kurdish, Persian and English) plus the app's own places. Pure Kotlin; unit-tested.
 *
 * Matching: the query and the names are normalised (Arabic/Persian letter variants, diacritics, digits, case), split
 * into words; every query word must occur in the entry (substring, so "حسین" finds "الحسين"). Common Persian words
 * are expanded to their Arabic equivalents ("حرم" → مرقد/عتبه/ضریح…, "بیمارستان" → مستشفی).
 * Memory: one normalised text blob + offsets (~2 bytes per character of names).
 */
class SearchIndex private constructor(
    private val kinds: Array<String>,
    private val latE5: IntArray,
    private val lonE5: IntArray,
    private val display: Array<String>,
    private val blob: String,
    private val starts: IntArray,
) {
    data class Hit(val kind: String, val lat: Double, val lon: Double, val name: String, val altNames: List<String>, val score: Double)

    val size get() = kinds.size

    fun search(query: String, nearLat: Double? = null, nearLon: Double? = null, limit: Int = 40): List<Hit> {
        val words = normalize(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val alts = words.map { expand(it) }
        // candidates from the most selective (longest) word
        val lead = alts.withIndex().maxByOrNull { (_, a) -> a.minOf { it.length } }!!.index
        val cand = HashSet<Int>()
        for (alt in alts[lead]) {
            var from = 0
            while (true) {
                val p = blob.indexOf(alt, from)
                if (p < 0) break
                cand += entryAt(p)
                from = p + 1
                if (cand.size > 20_000) break
            }
        }
        val hits = ArrayList<Hit>()
        val q = words.joinToString(" ")
        for (i in cand) {
            val text = blob.substring(starts[i], starts[i + 1])
            if (!alts.all { a -> a.any { text.contains(it) } }) continue
            var s = KIND_WEIGHT[kinds[i]] ?: 1.0
            val firstName = text.substringBefore('|')
            if (firstName == q) s += 6 else if (firstName.startsWith(q)) s += 4
            else if (text.split('|', ' ').any { it.startsWith(words[0]) || it.startsWith("ال" + words[0]) }) s += 2
            s -= firstName.length / 60.0
            if (nearLat != null && nearLon != null) {
                val d = approxKm(nearLat, nearLon, latE5[i] / 1e5, lonE5[i] / 1e5)
                s += 3.0 / (1.0 + d / 5.0)
            }
            val names = display[i].split('|')
            hits += Hit(kinds[i], latE5[i] / 1e5, lonE5[i] / 1e5, names.first(), names.drop(1), s)
        }
        return hits.sortedByDescending { it.score }.distinctBy { it.name + (it.lat * 200).toInt() + "," + (it.lon * 200).toInt() }.take(limit)
    }

    private fun entryAt(pos: Int): Int {
        var lo = 0; var hi = starts.size - 2
        while (lo < hi) { val m = (lo + hi + 1) / 2; if (starts[m] <= pos) lo = m else hi = m - 1 }
        return lo
    }

    companion object {
        private val KIND_WEIGHT = mapOf(
            "holy" to 9.0, "city" to 6.0, "town" to 4.5, "religious" to 4.0, "suburb" to 3.0, "medical" to 3.0, "hood" to 2.5,
            "village" to 2.0, "street" to 2.0, "water" to 2.0, "toilet" to 1.5, "pharmacy" to 2.0, "mosque" to 1.8, "police" to 1.8,
            "accommodation" to 1.6, "transport" to 1.6, "food" to 1.2, "rest" to 1.5, "poi" to 1.0, "mawkib" to 3.0,
        )

        /** Persian word → equivalents that appear in Arabic OSM names. */
        private val SYNONYMS: Map<String, List<String>> = mapOf(
            "حرم" to listOf("حرم", "مرقد", "عتبه", "ضریح", "مقام", "روضه", "shrine"),
            "آرامگاه" to listOf("مرقد", "ضریح", "مقبره"),
            "بیمارستان" to listOf("بیمارستان", "مستشفی", "hospital"),
            "درمانگاه" to listOf("درمانگاه", "مستوصف", "مرکز صحی", "عیاده", "clinic"),
            "داروخانه" to listOf("داروخانه", "صیدلیه", "pharmacy"),
            "مسجد" to listOf("مسجد", "جامع", "mosque"),
            "خیابان" to listOf("خیابان", "شارع", "street"),
            "پلیس" to listOf("پلیس", "شرطه", "police"),
            "هتل" to listOf("هتل", "فندق", "hotel"),
            "آب" to listOf("آب", "ماء", "water"),
            "میدان" to listOf("میدان", "ساحه", "square"),
            "پل" to listOf("پل", "جسر", "bridge"),
            "امام" to listOf("امام"),
            "حضرت" to listOf("حضرت", "ابی", "ابو"),
            "عباس" to listOf("عباس", "abbas"),
            "حسین" to listOf("حسین", "husayn", "hussein", "husain", "hussain"),
            "کاظمین" to listOf("کاظمین", "کاظمیه", "kadhim", "kazim"),
            "سامرا" to listOf("سامرا", "سامراء", "samarra"),
            "نجف" to listOf("نجف", "najaf"),
            "کربلا" to listOf("کربلا", "کربلاء", "karbala"),
            "بغداد" to listOf("بغداد", "baghdad"),
            "بصره" to listOf("بصره", "basra"),
        )

        private val SYN: Map<String, List<String>> by lazy { SYNONYMS.entries.associate { normalize(it.key) to it.value.map { v -> normalize(v) } } }

        fun expand(word: String): List<String> = SYN[word] ?: listOf(word)

        /** Arabic/Persian/Latin normalisation used for both the index and the query. */
        fun normalize(s: String): String {
            val sb = StringBuilder(s.length)
            for (ch in s.lowercase()) {
                val c = when (ch) {
                    'ي', 'ى', 'ئ', 'ې', 'ێ' -> 'ی'
                    'ك', 'ڪ' -> 'ک'
                    'ة', 'ۀ', 'ە', 'ہ' -> 'ه'
                    'أ', 'إ', 'آ', 'ٱ', 'ٲ' -> 'ا'
                    'ؤ' -> 'و'
                    '\u0640', '\u200f', '\u200e' -> null
                    '\u200c', '\u200d', '-', '_', '.', ',', '،', '(', ')', '/', '"', '\'', '«', '»', ':', '؛', ';' -> ' '
                    in '\u064B'..'\u065F', '\u0670' -> null
                    in '۰'..'۹' -> '0' + (ch - '۰')
                    in '٠'..'٩' -> '0' + (ch - '٠')
                    else -> ch
                }
                if (c != null) sb.append(c)
            }
            return sb.toString().replace(Regex("\\s+"), " ").trim()
        }

        private fun approxKm(a: Double, b: Double, c: Double, d: Double): Double {
            val x = (d - b) * kotlin.math.cos(Math.toRadians((a + c) / 2)) * 111.32
            val y = (c - a) * 110.54
            return kotlin.math.sqrt(x * x + y * y)
        }

        /** Extra entries the app adds on top of the OSM index (holy places, mawkibs…). */
        data class Extra(val kind: String, val lat: Double, val lon: Double, val names: List<String>)

        /** Reads "kind\tlatE5\tlonE5\tname|alt|…" lines. */
        fun load(input: InputStream, extras: List<Extra> = emptyList()): SearchIndex {
            val kinds = ArrayList<String>(140_000); val la = ArrayList<Int>(140_000); val lo = ArrayList<Int>(140_000)
            val disp = ArrayList<String>(140_000)
            val blob = StringBuilder(8_000_000); val starts = ArrayList<Int>(140_000)
            val kindPool = HashMap<String, String>()
            fun add(kind: String, lat: Int, lon: Int, names: String) {
                kinds += kindPool.getOrPut(kind) { kind }; la += lat; lo += lon; disp += names
                starts += blob.length
                blob.append(normalize(names.replace('|', '\u0001')).replace('\u0001', '|')).append('|')
            }
            extras.forEach { add(it.kind, (it.lat * 1e5).toInt(), (it.lon * 1e5).toInt(), it.names.joinToString("|")) }
            input.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    val p = line.split('\t')
                    if (p.size == 4) add(p[0], p[1].toIntOrNull() ?: return@forEach, p[2].toIntOrNull() ?: return@forEach, p[3])
                }
            }
            starts += blob.length
            return SearchIndex(kinds.toTypedArray(), la.toIntArray(), lo.toIntArray(), disp.toTypedArray(), blob.toString(), starts.toIntArray())
        }
    }
}
