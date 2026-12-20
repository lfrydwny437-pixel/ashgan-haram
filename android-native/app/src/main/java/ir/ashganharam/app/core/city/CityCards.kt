package ir.ashganharam.app.core.city

import ir.ashganharam.app.core.i18n.tr

/** Roadmap §2.21: a short card when the phone enters a pilgrimage city (city centre + radius; nearest wins). */
object CityCards {
    data class City(val id: String, val lat: Double, val lon: Double, val radiusM: Double)
    val CITIES = listOf(
        City("karbala", 32.6160, 44.0324, 7_000.0),
        City("najaf", 31.9960, 44.3148, 6_000.0),
        City("kufa", 32.0285, 44.4013, 3_000.0),
        City("kadhimiya", 33.3800, 44.3383, 4_000.0),
        City("samarra", 34.1985, 43.8738, 5_000.0),
    )
    private fun d(a: Double, b: Double, c: Double, e: Double): Double {
        val r = 6_371_000.0; val dLat = Math.toRadians(c - a); val dLon = Math.toRadians(e - b)
        val h = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(a)) * Math.cos(Math.toRadians(c)) * Math.sin(dLon / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(h.coerceIn(0.0, 1.0)))
    }
    /** The city whose circle holds the point; when circles overlap, the nearest centre. */
    fun cityAt(lat: Double, lon: Double): City? = CITIES.map { it to d(lat, lon, it.lat, it.lon) }.filter { (c, m) -> m <= c.radiusM }.minByOrNull { it.second }?.first
    /** Show the card when entering a different city than last time, at most once per city every 12 h. */
    fun shouldShow(city: String?, lastCity: String?, lastShownMs: Long, now: Long) = city != null && city != lastCity && now - lastShownMs > 12L * 60 * 60 * 1000

    fun name(id: String) = when (id) {
        "karbala" -> tr("کربلا", "كربلاء", "Karbala"); "najaf" -> tr("نجف", "النجف", "Najaf"); "kufa" -> tr("کوفه", "الكوفة", "Kufa")
        "kadhimiya" -> tr("کاظمین", "الكاظمية", "Kadhimiya"); else -> tr("سامرا", "سامراء", "Samarra")
    }
    /** Key places (general, well-known) and practical notes for each city. */
    fun highlights(id: String): List<String> = when (id) {
        "karbala" -> listOf(
            tr("حرم امام حسین (ع) و حرم حضرت عباس (ع)، و بین‌الحرمین میان آن دو", "حرم الإمام الحسين (ع) وحرم العباس (ع)، وبين الحرمين", "The shrines of Imam Husayn and al-Abbas, with Bayn al-Haramayn between them"),
            tr("در شلوغی اربعین، محل قرار را با نشانهٔ ثابت یا شمارهٔ عمود بگذارید، نه «جلوی حرم»", "في زحام الأربعين حدّد مكان اللقاء بعلامة ثابتة أو رقم عمود", "In Arbaeen crowds agree a meeting point by a fixed landmark or pole number, not «in front of the shrine»"),
            tr("انتهای مسیر پیاده‌روی نجف–کربلا (عمود ۱۴۱۶ تخمینی)", "نهاية طريق المشي النجف–كربلاء (العمود ١٤١٦ تقديريًا)", "End of the Najaf–Karbala walk (pole ~1416)"))
        "najaf" -> listOf(
            tr("حرم امام علی (ع)", "حرم الإمام علي (ع)", "The shrine of Imam Ali"),
            tr("وادی‌السلام در شمال شهر", "وادي السلام شمال المدينة", "Wadi al-Salam cemetery, north of the city"),
            tr("آغاز مسیر پیاده‌روی به کربلا (عمود ۱)", "بداية طريق المشي إلى كربلاء (العمود ١)", "Start of the walk to Karbala (pole 1)"))
        "kufa" -> listOf(
            tr("مسجد کوفه و مسجد سهله", "مسجد الكوفة ومسجد السهلة", "The Kufa mosque and the Sahla mosque"),
            tr("نزدیک نجف؛ رفت‌وآمد کوتاه با تاکسی", "قرب النجف؛ مسافة قصيرة بالتاكسي", "Next to Najaf; a short taxi ride"))
        "kadhimiya" -> listOf(
            tr("حرم امام کاظم (ع) و امام جواد (ع) در بغداد", "حرم الإمامين الكاظم والجواد (ع) في بغداد", "The shrine of Imams al-Kazim and al-Jawad in Baghdad"))
        else -> listOf(
            tr("حرم عسکریین (امام هادی و امام حسن عسکری ع) و سرداب غیبت", "حرم العسكريين (ع) والسرداب", "The al-Askari shrine (Imams al-Hadi and al-Askari) and the Sardab"))
    }
}
