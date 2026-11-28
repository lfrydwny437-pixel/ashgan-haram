/**
 * Quran reader data adapter for Ashgan Haram.
 *
 * Arabic text is sourced from the already imported Tanzil Uthmani dataset
 * (CC BY 3.0; verbatim only). Persian translation is QuranEnc persian_ih v1.1.3
 * via the Quran JSON CDN; preserve the provider's conditions and attribution.
 *
 * The adapter is source-agnostic for Arabic (the app lazily imports the local
 * JSON asset) and fetches Persian one chapter at a time. The canonical source
 * text is never normalized or modified.
 */
export const QURAN_READER_SOURCE = Object.freeze({
  arabic: {
    publisher: "Tanzil Project",
    edition: "Uthmani v1.1",
    license: "CC BY 3.0",
    url: "https://tanzil.net/docs/text_license",
    importedAsset: "assets/islamic/quran/arabic-uthmani.json"
  },
  persian: {
    publisher: "Rowwad Translation Center",
    edition: "QuranEnc Persian ih",
    version: "1.1.3",
    language: "fa",
    direction: "rtl",
    licenseTerms: "https://quranenc.com/en/home/api",
    source: "https://quranenc.com/en/browse/persian_ih/",
    chapterUrl: (number) => `https://quran-json.risanb.com/translations/persian-ih/chapters/${number}.json`
  },
  expectedSurahs: 114,
  expectedAyahs: 6236
});

export function validateSurahNumber(number) {
  if (!Number.isInteger(number) || number < 1 || number > 114) {
    throw new RangeError("شماره سوره باید بین ۱ تا ۱۱۴ باشد.");
  }
  return number;
}

/** Filter and map the canonical dataset without changing the Arabic text. */
export function getArabicSurah(dataset, number) {
  const surah = validateSurahNumber(number);
  if (!Array.isArray(dataset?.verses)) throw new TypeError("Arabic Quran dataset has an invalid shape.");
  const verses = dataset.verses
    .filter((verse) => verse.sura === surah)
    .map((verse) => ({
      id: `${verse.sura}:${verse.aya}`,
      text: verse.text
    }));
  if (!verses.length) throw new Error(`Arabic text for surah ${surah} was not found.`);
  return { id: surah, verses };
}

/** Verify Persian verse IDs and order against the canonical Arabic chapter. */
export function validateTranslationPair(arabic, persian, expectedAyahCount) {
  if (!Array.isArray(arabic?.verses) || !Array.isArray(persian?.verses)) {
    throw new TypeError("Quran source returned an invalid chapter structure.");
  }
  if (arabic.id !== persian.id || arabic.verses.length !== persian.verses.length) {
    throw new Error("Arabic and Persian chapter structures do not match.");
  }
  if (expectedAyahCount && arabic.verses.length !== expectedAyahCount) {
    throw new Error("Chapter ayah count does not match Tanzil chapter metadata.");
  }
  for (let index = 0; index < arabic.verses.length; index += 1) {
    const a = arabic.verses[index];
    const p = persian.verses[index];
    const expectedId = `${arabic.id}:${index + 1}`;
    if (a.id !== expectedId || p.id !== expectedId) {
      throw new Error(`Quran verse order/ID mismatch at ${expectedId}.`);
    }
    if (typeof a.text !== "string" || !a.text.trim() || typeof p.text !== "string" || !p.text.trim()) {
      throw new Error(`Quran verse text is missing at ${expectedId}.`);
    }
  }
  return true;
}

/**
 * Dependencies:
 * - loadArabicDataset(): Promise<the local arabic-uthmani.json object>
 * - fetchImpl: browser fetch
 * - store.getChapter(id), store.putChapter(record)
 *
 * Keep this lazy: create the reader only when the user opens Quran.
 */
export function createQuranReader({
  loadArabicDataset,
  fetchImpl = globalThis.fetch,
  store,
  surahs = [],
  expectedAyahCount = QURAN_READER_SOURCE.expectedAyahs
}) {
  if (typeof loadArabicDataset !== "function") throw new TypeError("Local Arabic Quran loader is required.");
  if (typeof fetchImpl !== "function") throw new TypeError("Fetch API is unavailable.");
  if (!store || typeof store.getChapter !== "function" || typeof store.putChapter !== "function") {
    throw new TypeError("Quran IndexedDB store adapter is required.");
  }

  let arabicPromise;
  const getDataset = () => {
    if (!arabicPromise) {
      arabicPromise = Promise.resolve().then(loadArabicDataset).then((moduleOrData) => {
        const data = moduleOrData?.default ?? moduleOrData;
        if (!Array.isArray(data?.verses) || data.verses.length !== expectedAyahCount) {
          throw new Error(`Bundled Tanzil Quran integrity check failed (expected ${expectedAyahCount} verses).`);
        }
        return data;
      }).catch((error) => {
        arabicPromise = undefined;
        throw error;
      });
    }
    return arabicPromise;
  };

  async function getSurah(number, { signal, forceRefresh = false } = {}) {
    const surah = validateSurahNumber(number);
    if (!forceRefresh) {
      const cached = await store.getChapter(surah);
      if (cached) return { ...cached, availability: "offline-ready", origin: "indexeddb" };
    }

    const [dataset, response] = await Promise.all([
      getDataset(),
      fetchImpl(QURAN_READER_SOURCE.persian.chapterUrl(surah), {
        signal,
        headers: { Accept: "application/json" }
      })
    ]);
    if (!response.ok) throw new Error("ترجمه فارسی دریافت نشد؛ اتصال را بررسی و دوباره تلاش کن.");
    const persian = await response.json();
    const arabic = getArabicSurah(dataset, surah);
    const metadata = surahs.find((item) => (item.number ?? item.id) === surah);
    validateTranslationPair(arabic, persian, metadata?.ayahCount ?? metadata?.total_verses);
    const record = {
      id: surah,
      arabic,
      persian,
      source: {
        arabic: QURAN_READER_SOURCE.arabic,
        persian: QURAN_READER_SOURCE.persian
      },
      downloadedAt: new Date().toISOString()
    };
    await store.putChapter(record);
    return { ...record, availability: "offline-ready", origin: "downloaded" };
  }

  async function downloadAll({ signal, onProgress } = {}) {
    let verses = 0;
    for (let number = 1; number <= 114; number += 1) {
      const chapter = await getSurah(number, { signal });
      verses += chapter.arabic.verses.length;
      onProgress?.({
        completedSurahs: number,
        totalSurahs: 114,
        completedAyahs: verses,
        totalAyahs: 6236,
        surah: number
      });
    }
    if (verses !== 6236) throw new Error(`Full Quran integrity check failed: ${verses} verses found.`);
    return { surahs: 114, ayahs: verses, translationVersion: "1.1.3", offlineReady: true };
  }

  return { getSurah, downloadAll };
}
