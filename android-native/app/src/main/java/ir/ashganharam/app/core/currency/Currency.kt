package ir.ashganharam.app.core.currency

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Iraqi dinar guide and a converter with a rate the USER enters (rates move and differ between exchangers, so the app
 * never pretends to know today's rate offline). Optionally, when the phone is online, a reference USD→IQD rate can be
 * fetched on request; the Toman rate is always entered by hand (no reliable public free-market source). Pure logic.
 */
object Currency {
    enum class Money(val code: String) { IQD("IQD"), USD("USD"), TOMAN("IRT") }

    /**
     * Rates are stored as "dinars per 1 unit": iqdPerUsd (e.g. 1 USD = 1 420 IQD) and iqdPer1000Toman
     * (e.g. 1 000 Toman = 13 IQD). Either can be null (not set yet).
     */
    data class Rates(val iqdPerUsd: Double?, val iqdPer1000Toman: Double?, val usdUpdatedMs: Long = 0, val tomanUpdatedMs: Long = 0, val usdSource: String = "")

    /** Persian/Arabic digits, thousands separators (٬ , ،) and the decimal sign (٫ .) are accepted. */
    fun parseNumber(s: String): Double? {
        val t = buildString {
            s.trim().forEach { c ->
                when (c) {
                    in '0'..'9' -> append(c)
                    in '۰'..'۹' -> append('0' + (c - '۰'))
                    in '٠'..'٩' -> append('0' + (c - '٠'))
                    '.', '٫' -> append('.')
                    ',', '٬', '،', ' ', '\u200c', '\u066c' -> {}
                    else -> return null
                }
            }
        }
        if (t.isEmpty() || t.count { it == '.' } > 1) return null
        return t.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
    }

    /** Converts [amount] of [from] into [to]; null when a needed rate is missing. */
    fun convert(amount: Double, from: Money, to: Money, r: Rates): Double? {
        if (from == to) return amount
        val iqd = when (from) {
            Money.IQD -> amount
            Money.USD -> r.iqdPerUsd?.takeIf { it > 0 }?.let { amount * it } ?: return null
            Money.TOMAN -> r.iqdPer1000Toman?.takeIf { it > 0 }?.let { amount / 1000.0 * it } ?: return null
        }
        return when (to) {
            Money.IQD -> iqd
            Money.USD -> r.iqdPerUsd?.takeIf { it > 0 }?.let { iqd / it }
            Money.TOMAN -> r.iqdPer1000Toman?.takeIf { it > 0 }?.let { iqd / it * 1000.0 }
        }
    }

    /** Dinars and tomans are shown whole; dollars with 2 decimals. Grouped by thousands. */
    fun format(v: Double, unit: Money): String {
        val scale = if (unit == Money.USD) 2 else 0
        val bd = BigDecimal(v).setScale(scale, RoundingMode.HALF_UP)
        val s = bd.toPlainString()
        val (int, frac) = s.split('.').let { it[0] to it.getOrNull(1) }
        val grouped = int.reversed().chunked(3).joinToString(",").reversed()
        return if (frac != null && frac.trimEnd('0').isNotEmpty()) "$grouped.$frac" else grouped
    }

    /** Which banknotes make up [iqd] (largest first) — helps recognise what to hand over. */
    fun notesFor(iqd: Long): List<Pair<Int, Int>> {
        var rest = iqd
        val out = ArrayList<Pair<Int, Int>>()
        for (n in Notes.denominations) { val k = rest / n; if (k > 0) { out += n to k.toInt(); rest -= k * n } }
        return out
    }

    /** Parses the "rates.USD.IQD" style answer of open.er-api.com (base USD); null when absent/implausible. */
    fun parseUsdIqd(json: String): Double? = runCatching {
        val o = org.json.JSONObject(json)
        if (o.optString("result") != "success") return null
        o.getJSONObject("rates").optDouble("IQD", Double.NaN).takeIf { it in 500.0..5000.0 }
    }.getOrNull()
}

/** Banknotes and coins of the Central Bank of Iraq in circulation (2003-present series and later reissues). */
object Notes {
    data class Note(val value: Int, val colorFa: String, val colorAr: String, val colorEn: String, val frontFa: String, val frontAr: String, val frontEn: String, val argb: Long)

    val notes = listOf(
        Note(250, "آبی", "أزرق", "Blue", "اسطرلاب؛ پشت: منارهٔ مارپیچ سامرا", "أسطرلاب؛ الظهر: ملوية سامراء", "Astrolabe; back: spiral minaret of Samarra", 0xFF4A78B5),
        Note(500, "آبی‌سبز", "أزرق مخضر", "Blue-green", "سد دوکان؛ پشت: گاو بالدار آشوری", "سد دوكان؛ الظهر: الثور المجنح الآشوري", "Dukan Dam; back: Assyrian winged bull", 0xFF3E9B95),
        Note(1000, "قهوه‌ای", "بني", "Brown", "سکهٔ دینار طلا (یا ستارهٔ آشوری در چاپ ۲۰۱۸)؛ پشت: مدرسهٔ مستنصریه", "دينار ذهبي (أو النجمة الآشورية في إصدار 2018)؛ الظهر: المدرسة المستنصرية", "Gold dinar coin (Assyrian star on the 2018 issue); back: Mustansiriya school", 0xFF8B5A3C),
        Note(5000, "آبی تیره", "أزرق داكن", "Dark blue", "آبشار گلی علی بگ؛ پشت: قلعهٔ اخیضر", "شلال كلي علي بك؛ الظهر: حصن الأخيضر", "Gali Ali Beg waterfall; back: al-Ukhaidir fortress", 0xFF27406E),
        Note(10000, "سبز", "أخضر", "Green", "ابن هیثم یا بنای آزادی (نصب الحریه)؛ پشت: منارهٔ حدباء موصل", "ابن الهيثم أو نصب الحرية؛ الظهر: المنارة الحدباء", "Ibn al-Haytham or the Freedom Monument; back: al-Hadba minaret, Mosul", 0xFF3F8A4E),
        Note(25000, "قرمز", "أحمر", "Red", "کشاورز با خوشهٔ گندم/کوزه؛ پشت: لوح حمورابی", "فلاح مع سنبلة/جرة؛ الظهر: مسلة حمورابي", "Farmer with wheat/jug; back: Code of Hammurabi", 0xFFB03A3A),
        Note(50000, "قهوه‌ای روشن", "بني فاتح", "Light brown", "چرخ آبی روی فرات و نخل؛ پشت: ماهیگیران و خانهٔ نیی هور", "ناعور على الفرات ونخيل؛ الظهر: صيادون وبيت القصب في الأهوار", "Water wheel on the Euphrates; back: marsh fishermen and reed house", 0xFFB28A57),
    )
    /** Coins (25, 50, 100 dinars) exist but are rarely seen; small prices are rounded to 250. */
    val coins = listOf(25, 50, 100)
    val denominations = notes.map { it.value }.sortedDescending()
}
