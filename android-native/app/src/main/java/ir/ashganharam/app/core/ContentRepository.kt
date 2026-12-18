package ir.ashganharam.app.core

import android.content.Context
import android.util.JsonReader
import org.json.JSONObject
import java.io.InputStreamReader
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.search.SearchIndex
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A well-known holy place (assets/map/holy-places.json; coordinates supplied by the owner or OSM). */
data class HolyPlace(
    val id: String, val nameFaRaw: String, val nameAr: String, val nameEn: String,
    val cityFa: String, val cityAr: String, val cityEn: String,
    val lat: Double, val lon: Double, val major: Boolean, val photoRes: Int?,
) {
    /** Name in the current UI language. */
    val nameFa: String get() = tr(nameFaRaw, nameAr, nameEn)
    val city: String get() = tr(cityFa, cityAr, cityEn)
}

data class ServiceCategory(val id: String, val labelFa: String, val priority: String)

/** A real OpenStreetMap node (not verified on the ground). */
data class ServicePoint(val id: String, val category: String, val lat: Double, val lon: Double, val name: String)

data class Surah(val number: Int, val name: String, val transliteration: String, val ayahCount: Int, val place: String)
data class Verse(val sura: Int, val aya: Int, val text: String)
data class Dhikr(val id: String, val arabic: String, val translationEn: String, val repeat: Int, val occasions: List<String>)
data class NameOfAllah(val number: Int, val arabic: String, val transliteration: String, val meaningEn: String)

class ContentRepository(private val context: Context) {
    private val photos = mapOf(
        "holy-husayn" to ir.ashganharam.app.R.drawable.hero_husayn_night,
        "holy-abbas" to ir.ashganharam.app.R.drawable.hero_abbas_night,
        "holy-bayn" to ir.ashganharam.app.R.drawable.hero_bayn_dusk,
        "holy-ali" to ir.ashganharam.app.R.drawable.photo_shrine_ali_najaf,
    )

    /** All holy places of Iraq the app knows (17); the four first ones are Karbala/Najaf. */
    val holyPlaces: List<HolyPlace> by lazy {
        runCatching {
            val arr = org.json.JSONArray(readAsset("map/holy-places.json"))
            (0 until arr.length()).map { i ->
                arr.getJSONObject(i).let { o ->
                    HolyPlace(o.getString("id"), o.getString("fa"), o.optString("ar"), o.optString("en"),
                        o.optString("cityFa"), o.optString("cityAr"), o.optString("cityEn"),
                        o.getDouble("lat"), o.getDouble("lon"), o.optBoolean("major"), photos[o.getString("id")])
                }
            }
        }.getOrDefault(emptyList())
    }

    private val searchLock = Mutex()
    @Volatile private var search: SearchIndex? = null
    /** Offline search over all of Iraq (~127k names) plus holy places; loaded on first use (~1 s). */
    suspend fun searchIndex(): SearchIndex = searchLock.withLock {
        search ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val extras = holyPlaces.map { SearchIndex.Companion.Extra("holy", it.lat, it.lon, listOf(it.nameFa, it.nameFaRaw, it.nameAr, it.nameEn).distinct()) }
            context.assets.open("search/search-index.tsv").use { SearchIndex.load(it, extras) }
        }.also { search = it }
    }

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
        } + listOf(ServiceCategory("police", tr("پلیس", "الشرطة", "Police"), "safety"))
        // schemaVersion 2: {"fields":["id","cat","lat","lon","name"], "rows":[[…], …]} for all of Iraq (~32k points)
        val osm = JSONObject(readAsset("osm/service-points-iraq.json"))
        serviceSource = osm.optString("source")
        val rows = osm.getJSONArray("rows")
        servicePoints = (0 until rows.length()).map { i ->
            rows.getJSONArray(i).let { r -> ServicePoint(r.getString(0), r.getString(1), r.getDouble(2), r.getDouble(3), r.optString(4)) }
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

    private val catAr = mapOf("water" to "ماء", "food" to "طعام وضيافة", "rest" to "استراحة", "medical" to "علاج وإسعاف", "pharmacy" to "صيدلية",
        "toilet" to "دورات مياه", "charging" to "شحن الهاتف", "accommodation" to "مبيت", "transport" to "نقل", "lost-found" to "المفقودات",
        "accessibility" to "خدمات كبار السن وذوي الإعاقة", "mawkib" to "موكب", "mosque" to "مسجد وصلاة", "ziyarat" to "مكان زيارة", "police" to "الشرطة")
    private val catEn = mapOf("water" to "Water", "food" to "Food & hospitality", "rest" to "Rest", "medical" to "Medical & first aid", "pharmacy" to "Pharmacy",
        "toilet" to "Toilets", "charging" to "Phone charging", "accommodation" to "Accommodation", "transport" to "Transport", "lost-found" to "Lost & found",
        "accessibility" to "Elderly & accessibility", "mawkib" to "Mawkib", "mosque" to "Mosque & prayer", "ziyarat" to "Shrine / ziyarat", "police" to "Police")

    /** Category name in the current UI language (the dataset itself is Persian). */
    fun categoryLabel(id: String): String {
        val fa = categories.firstOrNull { it.id == id }?.labelFa ?: id
        return tr(fa, catAr[id] ?: fa, catEn[id] ?: id)
    }
}
