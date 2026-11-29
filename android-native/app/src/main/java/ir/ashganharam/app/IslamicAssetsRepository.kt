package ir.ashganharam.app

import android.content.Context
import java.io.InputStream

/**
 * Reads the reviewed, bundled Islamic datasets from app assets.
 * The canonical files remain in /assets/islamic at repository root.
 * Call lazily from the Quran/Adhkar/Asma screens, never at cold start.
 */
class IslamicAssetsRepository(context: Context) {
    private val appContext = context.applicationContext

    fun openQuranArabic(): InputStream =
        appContext.assets.open("quran/arabic-uthmani.json")

    fun openQuranSurahMetadata(): InputStream =
        appContext.assets.open("quran/surahs.json")

    fun openQuranStructure(): InputStream =
        appContext.assets.open("quran/structure.json")

    fun openAdhkar(): InputStream =
        appContext.assets.open("adhkar/adhkar.json")

    fun openAsmaAlHusna(): InputStream =
        appContext.assets.open("asma/asma.json")
}
