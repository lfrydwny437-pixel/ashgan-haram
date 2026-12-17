package ir.ashganharam.app.core

import android.content.Context
import android.util.JsonReader
import org.json.JSONObject
import java.io.InputStreamReader

/** A fixed, well-known holy place. Coordinates supplied by the project owner. */
data class HolyPlace(val id: String, val nameFa: String, val city: String, val lat: Double, val lon: Double, val photoRes: Int?)

data class ServiceCategory(val id: String, val labelFa: String, val priority: String)

/** A real OpenStreetMap node (not verified on the ground). */
data class ServicePoint(val id: String, val category: String, val lat: Double, val lon: Double, val name: String)

data class Surah(val number: Int, val name: String, val transliteration: String, val ayahCount: Int, val place: String)
data class Verse(val sura: Int, val aya: Int, val text: String)
data class Dhikr(val id: String, val arabic: String, val translationEn: String, val repeat: Int, val occasions: List<String>)
data class NameOfAllah(val number: Int, val arabic: String, val transliteration: String, val meaningEn: String)

class ContentRepository(private val context: Context) {
    val holyPlaces: List<HolyPlace> = listOf(
        HolyPlace("holy-husayn", "حرم امام حسین (ع)", "کربلا", 32.6164, 44.0324, ir.ashganharam.app.R.drawable.photo_shrine_husayn_1),
        HolyPlace("holy-abbas", "حرم حضرت عباس (ع)", "کربلا", 32.6172, 44.0358, ir.ashganharam.app.R.drawable.photo_shrine_husayn_dome),
        // Midpoint between the two shrines (the Bayn al-Haramayn esplanade).
        HolyPlace("holy-bayn", "بین‌الحرمین", "کربلا", 32.6168, 44.0341, ir.ashganharam.app.R.drawable.photo_shrine_husayn_2),
        HolyPlace("holy-ali", "حرم امیرالمؤمنین (ع)", "نجف", 31.9958, 44.3146, ir.ashganharam.app.R.drawable.photo_shrine_ali_najaf),
    )

    @Volatile var categories: List<ServiceCategory> = emptyList(); private set
    @Volatile var servicePoints: List<ServicePoint> = emptyList(); private set
    @Volatile var serviceSource: String = ""; private set
    @Volatile var mawkibSourceStatus: String = ""; private set
    @Volatile var mawkibCount: Int = 0; private set
    @Volatile var surahs: List<Surah> = emptyList(); private set
    @Volatile private var versesBySura: Map<Int, List<Verse>> = emptyMap()
    @Volatile var quranVerseCount: Int = 0; private set
    @Volatile var quranIntegrityOk: Boolean = false; private set

    private fun readAsset(path: String) = context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun loadServices() {
        val cats = JSONObject(readAsset("service-categories.json")).getJSONArray("categories")
        categories = (0 until cats.length()).map { i ->
            cats.getJSONObject(i).let { ServiceCategory(it.getString("id"), it.getString("labelFa"), it.optString("priority")) }
        } + listOf(ServiceCategory("police", "پلیس", "safety"))
        val osm = JSONObject(readAsset("osm/service-points.json"))
        serviceSource = osm.optString("source")
        val pts = osm.getJSONArray("points")
        servicePoints = (0 until pts.length()).map { i ->
            pts.getJSONObject(i).let { ServicePoint(it.getString("id"), it.getString("cat"), it.getDouble("lat"), it.getDouble("lon"), it.optString("name")) }
        }
        val mk = JSONObject(readAsset("mawkib-catalog.json"))
        mawkibSourceStatus = mk.optString("sourceStatus")
        mawkibCount = mk.optJSONArray("records")?.length() ?: 0
    }

    /** Streams the Tanzil Uthmani text once and checks its verse count against Tanzil structure metadata. */
    fun loadQuran() {
        val meta = JSONObject(readAsset("quran/surahs.json")).getJSONArray("surahs")
        surahs = (0 until meta.length()).map { i ->
            meta.getJSONObject(i).let {
                Surah(it.getInt("number"), it.getString("name"), it.optString("transliteration"), it.getInt("ayahCount"), it.optString("revelationPlace"))
            }
        }
        val expected = JSONObject(readAsset("quran/structure.json")).getJSONObject("totals").getInt("ayahs")
        val map = HashMap<Int, MutableList<Verse>>()
        var count = 0
        JsonReader(InputStreamReader(context.assets.open("quran/arabic-uthmani.json"), Charsets.UTF_8)).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                if (r.nextName() == "verses") {
                    r.beginArray()
                    while (r.hasNext()) {
                        var s = 0; var a = 0; var t = ""
                        r.beginObject()
                        while (r.hasNext()) when (r.nextName()) {
                            "sura" -> s = r.nextInt(); "aya" -> a = r.nextInt(); "text" -> t = r.nextString(); else -> r.skipValue()
                        }
                        r.endObject()
                        map.getOrPut(s) { mutableListOf() }.add(Verse(s, a, t)); count++
                    }
                    r.endArray()
                } else r.skipValue()
            }
            r.endObject()
        }
        versesBySura = map
        quranVerseCount = count
        quranIntegrityOk = count == expected && surahs.all { (map[it.number]?.size ?: 0) == it.ayahCount }
    }

    fun verses(sura: Int): List<Verse> = versesBySura[sura].orEmpty()

    fun loadAdhkar(): List<Dhikr> = runCatching {
        val arr = JSONObject(readAsset("adhkar/adhkar.json")).getJSONArray("adhkar")
        (0 until arr.length()).map { i ->
            arr.getJSONObject(i).let { o ->
                val occ = o.optJSONArray("occasions")
                Dhikr(o.getString("id"), o.getString("arabic"), o.optString("translation"), o.optInt("repeat", 1),
                    if (occ == null) emptyList() else (0 until occ.length()).map { occ.getString(it) })
            }
        }
    }.getOrDefault(emptyList())

    fun loadAsma(): List<NameOfAllah> = runCatching {
        val arr = JSONObject(readAsset("asma/asma.json")).getJSONArray("names")
        (0 until arr.length()).map { i ->
            arr.getJSONObject(i).let { NameOfAllah(it.getInt("number"), it.getString("arabic"), it.optString("transliteration"), it.optString("meaning")) }
        }
    }.getOrDefault(emptyList())

    fun categoryLabel(id: String) = categories.firstOrNull { it.id == id }?.labelFa ?: id
}
